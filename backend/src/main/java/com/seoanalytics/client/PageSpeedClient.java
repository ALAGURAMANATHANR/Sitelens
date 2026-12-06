package com.seoanalytics.client;

import java.io.IOException;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Google PageSpeed Insights client. Used only when {@code PAGESPEED_API_KEY} is configured; without
 * the key this throws {@code PROVIDER_NOT_CONFIGURED} and no runtime numbers are ever fabricated.
 * Requests are idempotent GETs, so a single retry on connection errors is allowed.
 */
@Component
public class PageSpeedClient {

    public static final String PROVIDER_NAME = "Google PageSpeed Insights";

    /** Runtime metrics distilled from a PageSpeed Insights response. Any value may be {@code null}. */
    public record PageSpeedResult(
            Integer seoScore,
            Integer performanceScore,
            Integer largestContentfulPaintMs,
            Double cumulativeLayoutShift,
            Integer totalBlockingTimeMs,
            Integer firstContentfulPaintMs,
            Integer timeToFirstByteMs,
            Integer speedIndexMs,
            Integer interactionToNextPaintMs,
            Integer opportunities,
            Integer diagnostics) {

        /** Backwards-compatible constructor for older callers. */
        public PageSpeedResult(Integer seoScore, Integer performanceScore, Integer largestContentfulPaintMs) {
            this(seoScore, performanceScore, largestContentfulPaintMs, null, null, null, null, null, null,
                    null, null);
        }
    }

    private static final String HOST = "www.googleapis.com";
    private static final String PATH = "/pagespeedonline/v5/runPagespeed";
    private static final Logger log = LoggerFactory.getLogger(PageSpeedClient.class);

    private final AppProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient http;

    public PageSpeedClient(AppProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.pagespeed().connectMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    public boolean isConfigured() {
        return properties.pageSpeedConfigured();
    }

    public PageSpeedResult analyze(String pageUrl, boolean mobile) {
        if (!isConfigured()) {
            throw ApiException.providerNotConfigured(PROVIDER_NAME + " is not configured. Set PAGESPEED_API_KEY "
                    + "to enable runtime performance checks; on-page audits work without it.",
                    Map.of("missingProperties", java.util.List.of("PAGESPEED_API_KEY"), "provider", "pagespeed"));
        }
        String url = properties.pagespeed().endpoint()
                + "?url=" + encode(pageUrl)
                + "&strategy=" + (mobile ? "mobile" : "desktop")
                + "&category=seo&category=performance"
                + "&key=" + encode(properties.pagespeed().apiKey());
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofMillis(properties.pagespeed().requestMs()))
                .header("Accept", "application/json")
                .GET()
                .build();
        long start = System.nanoTime();
        try {
            HttpResponse<String> response = send(request);
            long durationMs = (System.nanoTime() - start) / 1_000_000L;
            log.info("provider-call provider={} host={} path={} status={} durationMs={}",
                    PROVIDER_NAME, HOST, PATH, response.statusCode(), durationMs);
            if (response.statusCode() >= 400) {
                throw new ClientException(ErrorCode.PROVIDER_ERROR,
                        "PageSpeed Insights returned HTTP " + response.statusCode() + ".");
            }
            return parse(response.body());
        } catch (HttpTimeoutException e) {
            log.warn("provider-timeout provider={} path={}", PROVIDER_NAME, PATH);
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT,
                    "PageSpeed Insights did not respond within " + properties.pagespeed().requestMs() + " ms.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT, "The PageSpeed Insights request was interrupted.");
        } catch (IOException e) {
            log.warn("provider-io-error provider={} path={} type={}", PROVIDER_NAME, PATH,
                    e.getClass().getSimpleName());
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "The PageSpeed Insights request failed (" + e.getClass().getSimpleName() + ").");
        }
    }

    private HttpResponse<String> send(HttpRequest request) throws IOException, InterruptedException {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (ConnectException e) {
            log.debug("provider-connect-retry provider={}", PROVIDER_NAME);
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        }
    }

    PageSpeedResult parse(String body) {
        JsonNode root;
        try {
            root = body == null ? null : mapper.readTree(body);
        } catch (JsonProcessingException e) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "PageSpeed Insights returned a malformed JSON payload.", e);
        }
        if (root == null || !root.isObject()) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "PageSpeed Insights returned a malformed JSON payload.");
        }
        JsonNode lighthouse = root.path("lighthouseResult");
        if (lighthouse.isMissingNode() || !lighthouse.isObject()) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "PageSpeed Insights returned no lighthouseResult.");
        }
        Integer seoScore = scaledScore(lighthouse.path("categories").path("seo").path("score"));
        Integer performanceScore = scaledScore(lighthouse.path("categories").path("performance").path("score"));
        JsonNode audits = lighthouse.path("audits");
        Integer lcp = numericValue(audits.path("largest-contentful-paint").path("numericValue"));
        Double cls = decimalValue(audits.path("cumulative-layout-shift").path("numericValue"));
        Integer tbt = numericValue(audits.path("total-blocking-time").path("numericValue"));
        Integer fcp = numericValue(audits.path("first-contentful-paint").path("numericValue"));
        Integer ttfb = numericValue(audits.path("server-response-time").path("numericValue"));
        Integer speedIndex = numericValue(audits.path("speed-index").path("numericValue"));
        Integer inp = numericValue(audits.path("interaction-to-next-paint").path("numericValue"));
        int opportunities = countOpportunities(audits);
        int diagnostics = countDiagnostics(audits);
        return new PageSpeedResult(seoScore, performanceScore, lcp, cls, tbt, fcp, ttfb, speedIndex, inp,
                opportunities, diagnostics);
    }

    private static Integer scaledScore(JsonNode score) {
        return score.isNumber() ? (int) Math.round(score.doubleValue() * 100.0) : null;
    }

    private static Integer numericValue(JsonNode value) {
        return value.isNumber() ? (int) Math.round(value.doubleValue()) : null;
    }

    private static Double decimalValue(JsonNode value) {
        return value.isNumber() ? value.doubleValue() : null;
    }

    private static int countOpportunities(JsonNode audits) {
        int count = 0;
        if (audits == null || !audits.isObject()) {
            return 0;
        }
        var fields = audits.fields();
        while (fields.hasNext()) {
            JsonNode audit = fields.next().getValue();
            if ("opportunity".equals(audit.path("details").path("type").asText())) {
                count++;
            }
        }
        return count;
    }

    private static int countDiagnostics(JsonNode audits) {
        int count = 0;
        if (audits == null || !audits.isObject()) {
            return 0;
        }
        var fields = audits.fields();
        while (fields.hasNext()) {
            JsonNode audit = fields.next().getValue();
            String mode = audit.path("scoreDisplayMode").asText("");
            if ("informative".equals(mode) || "manual".equals(mode) || "notApplicable".equals(mode)) {
                continue;
            }
            if (audit.path("score").isNumber() && audit.path("score").doubleValue() < 1.0) {
                count++;
            }
        }
        return count;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }
}
