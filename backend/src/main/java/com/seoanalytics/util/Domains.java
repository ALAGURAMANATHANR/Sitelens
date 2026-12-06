package com.seoanalytics.util;

import com.seoanalytics.exception.ApiException;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;

/**
 * Domain normalization helpers. Domains are matched on the exact host or a subdomain
 * of the target, ignoring a leading {@code www.}.
 */
public final class Domains {

    private Domains() {
    }

    /**
     * Accepts a bare domain, a host with port, or a full URL and returns the normalized host.
     */
    public static String normalize(String input) {
        if (input == null || input.isBlank()) {
            throw ApiException.invalid("A domain is required.");
        }
        String candidate = input.trim();
        if (candidate.contains("://")) {
            return hostOf(candidate);
        }
        candidate = candidate.split("[/?#]")[0];
        int colon = candidate.lastIndexOf(':');
        if (colon > 0 && candidate.indexOf(']') < colon) {
            candidate = candidate.substring(0, colon);
        }
        candidate = candidate.toLowerCase(Locale.ROOT);
        if (candidate.startsWith("www.")) {
            candidate = candidate.substring(4);
        }
        if (candidate.isBlank() || !candidate.contains(".") || candidate.startsWith(".") || candidate.endsWith(".")) {
            throw ApiException.invalid("'" + input + "' is not a valid domain name.");
        }
        if (!candidate.matches("[a-z0-9.-]+")) {
            throw ApiException.invalid("'" + input + "' is not a valid domain name.");
        }
        return candidate;
    }

    public static String hostOf(String url) {
        try {
            URI uri = new URI(url.trim());
            String host = uri.getHost();
            if (host == null) {
                throw ApiException.invalid("'" + url + "' does not contain a valid host.");
            }
            host = host.toLowerCase(Locale.ROOT);
            return host.startsWith("www.") ? host.substring(4) : host;
        } catch (URISyntaxException e) {
            throw ApiException.invalid("'" + url + "' is not a valid URL.");
        }
    }

    public static Optional<String> tryHostOf(String url) {
        try {
            return Optional.of(hostOf(url));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }

    /**
     * True when {@code candidateHost} is the target domain or a subdomain of it.
     */
    public static boolean hostMatches(String candidateHost, String targetDomain) {
        if (candidateHost == null || targetDomain == null) {
            return false;
        }
        String host = candidateHost.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) {
            host = host.substring(4);
        }
        String target = targetDomain.toLowerCase(Locale.ROOT);
        return host.equals(target) || host.endsWith("." + target);
    }
}
