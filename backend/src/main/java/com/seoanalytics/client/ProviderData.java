package com.seoanalytics.client;

import java.util.List;

/**
 * Provider-neutral data types shared by every {@link SeoDataProvider} implementation.
 *
 * <p>Keeping the value types here means measured providers (DataForSEO, SerpApi) and an
 * estimated provider (OpenAI) return exactly the same shape to the services and the
 * API. Every response additionally carries a provenance label so estimated values are
 * never presented as measured ones.</p>
 */
public final class ProviderData {

    /** Provenance label for values measured by DataForSEO. */
    public static final String SOURCE_MEASURED = "dataforseo";

    /** Provenance label for values measured by SerpApi. */
    public static final String SOURCE_SERPAPI = "serpapi";

    /** Provenance label for values estimated by a language model. */
    public static final String SOURCE_ESTIMATE = "openai-estimate";

    private ProviderData() {
    }

    /** A single organic SERP result. {@code position} is never 0. */
    public record SerpItem(Integer position, String url, String title, String snippet) {
    }

    /** A SERP surface that appeared alongside the organic results. */
    public record SerpFeature(String key) {
    }

    /**
     * Parsed organic results, the requested depth, and the SERP features observed on the
     * results page. Feature keys are stable API values; labels live in {@code SerpFeatures}.
     */
    public record SerpResult(List<SerpItem> items, int depth, List<SerpFeature> features) {
        public SerpResult {
            items = items == null ? List.of() : List.copyOf(items);
            features = features == null ? List.of() : List.copyOf(features);
        }

        public SerpResult(List<SerpItem> items, int depth) {
            this(items, depth, List.of());
        }
    }

    /** Backlink summary metrics; any value may be {@code null} when unavailable. */
    public record BacklinkSummary(Integer domainRank, Integer referringDomains, Long backlinks,
                                  Integer referringPages) {
    }

    /** Organic domain metrics returned by DataForSEO Labs for one market. */
    public record DomainOverview(Long organicTraffic, Long organicKeywords) {
    }

    /**
     * A provider value together with provenance. {@code providerKey} identifies the
     * provider that actually answered after failover; it is null for direct client calls
     * that predate the chain.
     */
    public record ProviderValue<T>(T value, boolean cached, String providerKey, String providerName,
                                   String source, boolean fallback, List<Attempt> attempts) {
        public ProviderValue {
            attempts = attempts == null ? List.of() : List.copyOf(attempts);
        }

        public ProviderValue(T value, boolean cached) {
            this(value, cached, null, null, null, false, List.of());
        }

        /** One provider call attempt, retained for logs and API provenance. */
        public record Attempt(String providerKey, String providerName, boolean success,
                              String errorCode, long durationMs) {
        }
    }

    /**
     * Maps a stored provider key to the provenance label exposed by the API.
     * Unknown or legacy keys are treated as DataForSEO because that was the first
     * measured provider and existing rows predate the newer provider keys.
     */
    public static String sourceOf(String providerKey) {
        if ("openai".equals(providerKey)) {
            return SOURCE_ESTIMATE;
        }
        if ("serpapi".equals(providerKey)) {
            return SOURCE_SERPAPI;
        }
        return SOURCE_MEASURED;
    }

    /** Human-readable provider name for a stored provider key. */
    public static String providerNameOf(String providerKey) {
        if ("openai".equals(providerKey)) {
            return "OpenAI";
        }
        if ("serpapi".equals(providerKey)) {
            return "SerpApi";
        }
        return "DataForSEO";
    }

    /** True when the stored provider key belongs to an estimating provider. */
    public static boolean estimated(String providerKey) {
        return "openai".equals(providerKey);
    }
}
