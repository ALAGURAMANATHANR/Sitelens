package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Dashboard aggregates. Every value is derived from persisted data; nothing is fabricated.
 */
public record OverviewResponse(
        long totalAudits,
        Double averageSeoScore,
        Instant lastAuditAt,
        List<ScoreBucket> scoreDistribution,
        List<RecentAudit> recentAudits,
        KeywordSummary keywordSummary,
        List<RankTrendPoint> rankTrend,
        DomainSummary domainSummary,
        List<ActivityItem> recentActivity) {

    public record ScoreBucket(String range, long count) {
    }

    public record RecentAudit(String id, String url, int seoScore, int criticalCount, int warningCount,
                              Instant checkedAt) {
    }

    public record KeywordSummary(long tracked, long improved, long declined, long unchanged, long notFound) {
    }

    public record RankTrendPoint(Instant checkedAt, String keyword, Integer position, boolean found) {
    }

    public record DomainSummary(boolean configured, String provider, String source, String domain,
                                String metricName, Integer domainRank, Integer referringDomains, Long backlinks,
                                Instant lastUpdated) {
    }

    public record ActivityItem(String type, String message, Instant at, String href) {
    }
}
