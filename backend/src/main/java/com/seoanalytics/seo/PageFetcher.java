package com.seoanalytics.seo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.seoanalytics.client.ClientException;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Fetches the audited page over HTTP. Redirects are never followed by the HTTP client; instead each
 * {@code Location} target is re-validated by {@link UrlGuard}, which blocks SSRF on every hop. Only
 * HTML responses are accepted, at most {@code app.audit.max-html-bytes} are downloaded, and timeouts
 * are always enforced.
 */
@Component
public class PageFetcher {

    public static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36";
    private static final Set<Integer> REDIRECT_STATUSES = Set.of(301, 302, 303, 307, 308);
    private static final int MAX_REDIRECTS = 5;
    private static final Pattern CHARSET = Pattern.compile("charset=\\s*\"?([^;\"\\s]+)", Pattern.CASE_INSENSITIVE);
    private static final Logger log = LoggerFactory.getLogger(PageFetcher.class);

    public record RedirectHop(String from, String to, int status) {
    }

    /** The fetched page. {@code body} is capped and decoded using {@code charset}. */
    public record FetchedPage(
            String requestedUrl,
            String finalUrl,
            int status,
            List<RedirectHop> redirects,
            byte[] body,
            String charset,
            String contentType,
            Map<String, String> headers,
            long elapsedMs,
            boolean redirectLoop) {

        /** Backwards-compatible constructor for callers that predate redirect-loop reporting. */
        public FetchedPage(String requestedUrl, String finalUrl, int status, List<RedirectHop> redirects,
                           byte[] body, String charset, String contentType, Map<String, String> headers,
                           long elapsedMs) {
            this(requestedUrl, finalUrl, status, redirects, body, charset, contentType, headers, elapsedMs, false);
        }
    }

    /** Outcome of a single broken-link probe. A null status means the link was unreachable. */
    public record LinkCheckResult(String url, Integer status, String reason) {
    }

    /** A small non-HTML resource such as robots.txt. Failures are represented, never thrown. */
    public record TextResource(String url, Integer status, String body, Map<String, String> headers, String reason) {
        public boolean ok() {
            return status != null && status >= 200 && status < 300 && body != null;
        }
    }

    private final UrlGuard urlGuard;
    private final AppProperties properties;
    private final HttpClient http;

    public PageFetcher(UrlGuard urlGuard, AppProperties properties) {
        this.urlGuard = urlGuard;
        this.properties = properties;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.audit().connectMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Validates, fetches and returns the final HTML page or throws an {@code ApiException}. */
    public FetchedPage fetch(String rawUrl) {
        URI current = urlGuard.validate(rawUrl);
        long start = System.nanoTime();
        List<RedirectHop> hops = new ArrayList<>();
        Set<String> visited = new java.util.LinkedHashSet<>();
        visited.add(current.toString());
        int redirects = 0;

        while (true) {
            HttpResponse<InputStream> response = send(current);
            int status = response.statusCode();
            if (REDIRECT_STATUSES.contains(status)) {
                if (redirects >= MAX_REDIRECTS) {
                    close(response);
                    throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                            "Too many redirects (more than " + MAX_REDIRECTS + ") while fetching "
                                    + current.getHost() + ".");
                }
                String location = response.headers().firstValue("location").orElse(null);
                if (location == null || location.isBlank()) {
                    close(response);
                    throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                            "The server answered with HTTP " + status + " but sent no Location header.");
                }
                URI next;
                try {
                    next = current.resolve(location.trim());
                } catch (IllegalArgumentException e) {
                    close(response);
                    throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                            "The server sent an invalid redirect Location header.", e);
                }
                next = urlGuard.validate(next);
                Map<String, String> hopHeaders = flatten(response.headers());
                close(response);
                hops.add(new RedirectHop(current.toString(), next.toString(), status));
                if (!visited.add(next.toString())) {
                    long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
                    log.info("fetch-redirect-loop host={} status={} hops={} durationMs={}",
                            current.getHost(), status, hops.size(), elapsedMs);
                    return new FetchedPage(rawUrl, next.toString(), status, List.copyOf(hops), new byte[0],
                            StandardCharsets.UTF_8.name(), "text/html", hopHeaders, elapsedMs, true);
                }
                current = next;
                redirects++;
                continue;
            }

            String contentType = response.headers().firstValue("content-type").orElse(null);
            if (contentType == null || !contentType.toLowerCase(Locale.ROOT).contains("html")) {
                close(response);
                throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                        "The URL responded with Content-Type '"
                                + (contentType == null ? "none" : truncate(contentType)) + "' instead of HTML.");
            }

            Body body = readCapped(response.body(), contentType);
            Map<String, String> headers = flatten(response.headers());
            long elapsedMs = (System.nanoTime() - start) / 1_000_000L;
            log.info("fetch host={} status={} hops={} bytes={} durationMs={}", current.getHost(), status,
                    redirects, body.bytes(), elapsedMs);
            return new FetchedPage(rawUrl, current.toString(), status, List.copyOf(hops), body.bytesArray(),
                    body.charset().name(), contentType, headers, elapsedMs);
        }
    }

    /**
     * Probes a single link with a HEAD request. This never throws: SSRF rejections, timeouts and
     * connection failures are reported as an unreachable link so they are not mistaken for a 404.
     */
    public LinkCheckResult checkLink(String url, String baseUrl) {
        String target = url;
        try {
            if (baseUrl != null && !baseUrl.isBlank()) {
                try {
                    target = URI.create(baseUrl).resolve(url).toString();
                } catch (IllegalArgumentException ignored) {
                    target = url;
                }
            }
            URI validated = urlGuard.validate(target);
            HttpRequest request = HttpRequest.newBuilder(validated)
                    .timeout(Duration.ofMillis(properties.audit().brokenLinkMs()))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "*/*")
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            return new LinkCheckResult(target, status, null);
        } catch (HttpTimeoutException e) {
            return new LinkCheckResult(target, null, "timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new LinkCheckResult(target, null, "interrupted");
        } catch (IOException e) {
            return new LinkCheckResult(target, null, "unreachable");
        } catch (RuntimeException e) {
            return new LinkCheckResult(target, null, "unreachable");
        }
    }

    /**
     * Fetches a small text resource such as {@code robots.txt}. Redirects are followed manually so
     * every hop is SSRF-validated. This method never throws: failures are returned in
     * {@link TextResource#reason()}.
     */
    public TextResource fetchText(String rawUrl) {
        String requested = rawUrl;
        try {
            URI current = urlGuard.validate(rawUrl);
            for (int hop = 0; hop < 3; hop++) {
                HttpRequest request = HttpRequest.newBuilder(current)
                        .timeout(Duration.ofMillis(properties.audit().requestMs()))
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "text/plain,application/xml,text/xml,*/*;q=0.5")
                        .GET()
                        .build();
                HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                int status = response.statusCode();
                if (REDIRECT_STATUSES.contains(status)) {
                    String location = response.headers().firstValue("location").orElse(null);
                    close(response);
                    if (location == null || location.isBlank()) {
                        return new TextResource(current.toString(), status, null, Map.of(),
                                "redirect without Location");
                    }
                    current = urlGuard.validate(current.resolve(location.trim()));
                    continue;
                }
                String contentType = response.headers().firstValue("content-type").orElse("text/plain");
                Body body = readCapped(response.body(), contentType);
                return new TextResource(current.toString(), status,
                        new String(body.bytesArray(), body.charset()),
                        flatten(response.headers()), null);
            }
            return new TextResource(requested, null, null, Map.of(), "too many redirects");
        } catch (HttpTimeoutException e) {
            return new TextResource(requested, null, null, Map.of(), "timed out");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new TextResource(requested, null, null, Map.of(), "interrupted");
        } catch (IOException e) {
            return new TextResource(requested, null, null, Map.of(), "unreachable");
        } catch (RuntimeException e) {
            return new TextResource(requested, null, null, Map.of(), "unreachable");
        }
    }

    private HttpResponse<InputStream> send(URI uri) {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(properties.audit().requestMs()))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .GET()
                .build();
        int attempts = Math.max(1, properties.audit().retries());
        for (int attempt = 0; attempt < attempts; attempt++) {
            try {
                return http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            } catch (ConnectException e) {
                if (attempt < attempts - 1) {
                    log.debug("fetch-connect-retry host={}", uri.getHost());
                    continue;
                }
                throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                        "Connection to " + uri.getHost() + " failed.", e);
            } catch (HttpTimeoutException e) {
                throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                        "Fetching " + uri.getHost() + " timed out after "
                                + properties.audit().requestMs() + " ms.", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED, "The fetch was interrupted.", e);
            } catch (IOException e) {
                throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED,
                        "Could not fetch " + uri.getHost() + " (" + e.getClass().getSimpleName() + ").", e);
            }
        }
        throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED, "Could not fetch " + uri.getHost() + ".");
    }

    private record Body(byte[] bytesArray, Charset charset, long bytes) {
    }

    private Body readCapped(InputStream stream, String contentType) {
        int cap = properties.audit().maxHtmlBytes();
        Charset charset = charsetOf(contentType);
        try (InputStream in = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream(8192);
            byte[] chunk = new byte[8192];
            long total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                int toWrite = read;
                if (total + read > cap) {
                    toWrite = (int) (cap - total);
                }
                buffer.write(chunk, 0, toWrite);
                total += toWrite;
                if (total >= cap) {
                    break;
                }
            }
            return new Body(buffer.toByteArray(), charset, total);
        } catch (IOException e) {
            throw new ClientException(ErrorCode.UPSTREAM_FETCH_FAILED, "The response body could not be read.", e);
        }
    }

    private static Charset charsetOf(String contentType) {
        if (contentType == null) {
            return StandardCharsets.UTF_8;
        }
        Matcher matcher = CHARSET.matcher(contentType);
        if (matcher.find()) {
            try {
                return Charset.forName(matcher.group(1));
            } catch (RuntimeException ignored) {
                return StandardCharsets.UTF_8;
            }
        }
        return StandardCharsets.UTF_8;
    }

    private static Map<String, String> flatten(java.net.http.HttpHeaders headers) {
        Map<String, String> flattened = new LinkedHashMap<>();
        headers.map().forEach((name, values) ->
                flattened.put(name.toLowerCase(Locale.ROOT), String.join(", ", values)));
        return flattened;
    }

    private static void close(HttpResponse<InputStream> response) {
        try {
            response.body().close();
        } catch (IOException ignored) {
            // Closing a discarded body can fail silently.
        }
    }

    private static String truncate(String value) {
        return value.length() <= 120 ? value : value.substring(0, 120) + "…";
    }
}
