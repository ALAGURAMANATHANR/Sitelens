package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Domain authority metrics. Every value is explicitly attributed to its provider;
 * DataForSEO's Domain Rank is never labelled as Moz Domain Authority.
 *
 * <p>{@code source} is {@code dataforseo} for measured snapshots and
 * {@code openai-estimate} for OpenAI estimates. OpenAI cannot measure backlink
 * counts, so those fields are {@code null} on estimated responses.</p>
 */
public record DomainRatingResponse(
        String domain,
        String provider,
        String providerKey,
        String source,
        String metricName,
        Metrics metrics,
        List<HistoryPoint> history,
        Instant fetchedAt,
        String freshness,
        List<String> notes,
        ReaAnalytics rea) {

    public record Metrics(Integer domainRank, Integer referringDomains, Long backlinks, Integer referringPages) {
    }

    public record HistoryPoint(Instant recordedAt, Integer domainRank, Integer referringDomains, Long backlinks,
                               String source) {
    }
}
