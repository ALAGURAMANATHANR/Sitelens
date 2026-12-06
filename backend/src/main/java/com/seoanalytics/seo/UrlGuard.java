package com.seoanalytics.seo;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * SSRF guard. Rejects anything that is not a plain {@code http}/{@code https} URL pointing at a
 * public host. Every address a hostname resolves to is checked, so DNS rebinding to a private
 * range is refused as well.
 */
@Component
public class UrlGuard {

    @FunctionalInterface
    interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final Set<String> BLOCKED_HOSTS = Set.of(
            "localhost",
            "metadata.google.internal",
            "metadata.goog",
            "instance-data");
    private static final List<String> BLOCKED_SUFFIXES = List.of(
            ".localhost", ".local", ".internal", ".localdomain");
    private static final Set<Integer> ALLOWED_PORTS = Set.of(-1, 80, 443);
    private static final Pattern IPV4_LITERAL = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");

    private final Resolver resolver;

    public UrlGuard() {
        this(InetAddress::getAllByName);
    }

    UrlGuard(Resolver resolver) {
        this.resolver = resolver;
    }

    /** Parses and validates a raw URL, throwing {@code URL_NOT_ALLOWED} when it is rejected. */
    public URI validate(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw rejected("URL must not be empty.");
        }
        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException e) {
            throw rejected("URL could not be parsed.");
        }
        return validate(uri);
    }

    /** Validates an already parsed URL. */
    public URI validate(URI uri) {
        if (uri == null) {
            throw rejected("URL must not be empty.");
        }
        String scheme = uri.getScheme();
        if (scheme == null) {
            throw ApiException.invalid("The URL must include an http:// or https:// scheme.");
        }
        if (!(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))) {
            throw rejected("Only http and https URLs are allowed.");
        }
        if (uri.getUserInfo() != null) {
            throw rejected("URLs containing credentials (user:pass@) are not allowed.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw rejected("The URL host is missing.");
        }
        int port = uri.getPort();
        if (!ALLOWED_PORTS.contains(port)) {
            throw rejected("Only the default http/https ports (80/443) are allowed.");
        }

        String normalized = normalizeHost(host);
        if (BLOCKED_HOSTS.contains(normalized) || BLOCKED_SUFFIXES.stream().anyMatch(normalized::endsWith)) {
            throw rejected("The host '" + normalized + "' is not allowed.");
        }

        if (IPV4_LITERAL.matcher(normalized).matches() || normalized.contains(":")) {
            InetAddress literal;
            try {
                literal = InetAddress.getByName(normalized);
            } catch (UnknownHostException e) {
                throw rejected("The IP address '" + normalized + "' is not valid.");
            }
            checkAddress(literal, normalized);
        } else {
            InetAddress[] addresses;
            try {
                addresses = resolver.resolve(normalized);
            } catch (UnknownHostException e) {
                // A host that cannot be resolved is not an SSRF concern: the fetch simply
                // cannot happen, so it is reported as an upstream fetch failure.
                throw new ApiException(ErrorCode.UPSTREAM_FETCH_FAILED,
                        "The host '" + normalized + "' could not be resolved.");
            }
            if (addresses.length == 0) {
                throw rejected("The host '" + normalized + "' did not resolve to any address.");
            }
            for (InetAddress address : addresses) {
                checkAddress(address, normalized);
            }
        }
        return uri;
    }

    private void checkAddress(InetAddress address, String host) {
        if (address.isAnyLocalAddress()) {
            throw rejected(host, "it resolves to a wildcard address");
        }
        if (address.isLoopbackAddress()) {
            throw rejected(host, "it resolves to a loopback address");
        }
        if (address.isLinkLocalAddress()) {
            throw rejected(host, "it resolves to a link-local address");
        }
        if (address.isSiteLocalAddress()) {
            throw rejected(host, "it resolves to a private (site-local) address");
        }
        if (address.isMulticastAddress()) {
            throw rejected(host, "it resolves to a multicast address");
        }
        byte[] bytes = address.getAddress();
        if (bytes.length == 4) {
            checkIpv4(bytes, host);
        } else if (bytes.length == 16) {
            checkIpv6(bytes, host);
        }
    }

    private void checkIpv4(byte[] bytes, String host) {
        int first = bytes[0] & 0xff;
        int second = bytes[1] & 0xff;
        int third = bytes[2] & 0xff;
        if (first == 0) {
            throw rejected(host, "it resolves into 0.0.0.0/8");
        }
        if (first == 100 && second >= 64 && second <= 127) {
            throw rejected(host, "it resolves into the CGNAT range 100.64.0.0/10");
        }
        if (first == 169 && second == 254) {
            throw rejected(host, "it resolves into the link-local/metadata range 169.254.0.0/16");
        }
        if (first == 192 && second == 0 && third == 0) {
            throw rejected(host, "it resolves into 192.0.0.0/24");
        }
        if (first == 198 && (second == 18 || second == 19)) {
            throw rejected(host, "it resolves into the benchmarking range 198.18.0.0/15");
        }
    }

    private void checkIpv6(byte[] bytes, String host) {
        if ((bytes[0] & 0xfe) == 0xfc) {
            throw rejected(host, "it resolves into the IPv6 unique-local range fc00::/7");
        }
        boolean ipv4Mapped = true;
        for (int i = 0; i < 10; i++) {
            if (bytes[i] != 0) {
                ipv4Mapped = false;
                break;
            }
        }
        if (ipv4Mapped && (bytes[10] & 0xff) == 0xff && (bytes[11] & 0xff) == 0xff) {
            checkIpv4(new byte[] {bytes[12], bytes[13], bytes[14], bytes[15]}, host);
        }
    }

    private static String normalizeHost(String host) {
        String value = host.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        while (value.endsWith(".")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static ApiException rejected(String message) {
        return new ApiException(ErrorCode.URL_NOT_ALLOWED, message);
    }

    private static ApiException rejected(String host, String reason) {
        return new ApiException(ErrorCode.URL_NOT_ALLOWED, "The host '" + host + "' is not allowed: " + reason + ".");
    }
}
