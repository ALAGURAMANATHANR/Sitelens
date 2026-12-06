package com.seoanalytics.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Strongly typed {@code app.*} configuration: provider credentials (read from the
 * backend environment only), CORS origins, timeouts, cache TTLs, rate limits and
 * result depth.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        Cors cors,
        DataForSeo dataforseo,
        SerpApi serpapi,
        OpenAi openai,
        PageSpeed pagespeed,
        Audit audit,
        Cache cache,
        Keyword keyword,
        Provider provider,
        Scheduler scheduler,
        Domain domain,
        RateLimit rateLimit) {

    /** Browser origins allowed to call the API (defaults to the Vite dev server). */
    public record Cors(List<String> allowedOrigins) {
    }

    public record DataForSeo(String login, String password, String baseUrl, long connectMs, long requestMs) {
    }

    /**
     * SerpApi configuration for measured Google organic results. The API key is read
     * from {@code SERP_API_KEY} and sent as the {@code api_key} query parameter.
     */
    public record SerpApi(String key, String baseUrl, long connectMs, long requestMs) {
    }

    /**
     * OpenAI configuration for the estimated data provider. The API key is read from
     * {@code OPENAI_API_KEY}; the model defaults to a JSON-capable model.
     */
    public record OpenAi(String apiKey, String model, String baseUrl, long connectMs, long requestMs) {
    }

    public record PageSpeed(String apiKey, String endpoint, long connectMs, long requestMs) {
    }

    /** Limits and timeouts for fetching the audited page and checking its links. */
    public record Audit(long connectMs, long requestMs, long brokenLinkMs, int maxBrokenLinks,
                        int maxHtmlBytes, int retries) {
    }

    public record Cache(int serpSeconds, int backlinkSeconds, int pagespeedSeconds) {
    }

    public record Keyword(int defaultDepth, int historyLimit, long dedupeWindowMs) {
    }

    /**
     * Policy for measured SERP provider calls. Attempts are per provider; failover moves
     * to the next configured provider after retryable failures. The circuit breaker and
     * token bucket are per application instance.
     */
    public record Provider(int maxAttempts, long retryBackoffMs, int circuitFailureThreshold,
                           long circuitCooldownMs, int requestsPerMinute) {
    }

    /**
     * Local scheduled-check policy. Disabled by default so a fresh checkout never spends
     * provider quota without an explicit opt-in.
     */
    public record Scheduler(boolean enabled, long intervalMs, int batchSize, long initialDelayMs) {
    }

    public record Domain(int cacheMinutes, long dedupeWindowMs) {
    }

    public record RateLimit(boolean enabled, int maxBodyBytes) {
    }

    public String[] allowedOriginsArray() {
        if (cors == null || cors.allowedOrigins() == null || cors.allowedOrigins().isEmpty()) {
            return new String[] {"http://localhost:5173"};
        }
        return cors.allowedOrigins().stream()
                .filter(origin -> origin != null && !origin.isBlank())
                .map(String::trim)
                .toArray(String[]::new);
    }

    public boolean dataForSeoConfigured() {
        return dataforseo != null && hasText(dataforseo.login()) && hasText(dataforseo.password());
    }

    public boolean serpApiConfigured() {
        return serpapi != null && hasText(serpapi.key());
    }

    public boolean openAiConfigured() {
        return openai != null && hasText(openai.apiKey());
    }

    public boolean pageSpeedConfigured() {
        return pagespeed != null && hasText(pagespeed.apiKey());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
