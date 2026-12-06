package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Full on-page audit report. Mirrors the response documented in docs/API.md.
 */
public record AuditResponse(
        String id,
        String url,
        String finalUrl,
        Integer httpStatus,
        List<Redirect> redirects,
        Instant checkedAt,
        int seoScore,
        Summary summary,
        List<CategoryScore> categories,
        List<Finding> findings,
        Technical technical,
        List<AiCrawler> aiCrawlers,
        AnalysisScope analysisScope,
        ReaAnalytics rea) {

    public record Redirect(String from, String to, int status) {
    }

    public record Summary(int critical, int warning, int passed, int info, int total,
                          int errors, int warnings, int notices, int unavailable) {
    }

    public record CategoryScore(String key, String label, Integer score, int weight, int maxScore) {
    }

    public record Finding(String id, String category, String label, String severity, String priority,
                          String message, String recommendation, String actual, String expected, String source,
                          String requires, String why, List<String> affected) {
    }

    public record Technical(long pageSizeBytes, int htmlLength, long elapsedMs, Images images, Links links) {
    }

    public record Images(int total, int withAlt) {
    }

    public record Links(int internal, int external, int broken, List<BrokenLink> brokenItems) {
    }

    public record BrokenLink(String url, Integer status, String reason) {
    }

    /**
     * Crawl permission for one AI crawler. {@code status} is {@code allowed}, {@code blocked}
     * or {@code unavailable}; it is not a statement about citations or rankings.
     */
    public record AiCrawler(String key, String bot, String engine, String surface, String status,
                            boolean explicit, String rule, String note) {
    }

    public record AnalysisScope(boolean staticHtml, boolean browserRendering, boolean pageSpeedInsights,
                                List<String> limitations) {
    }
}
