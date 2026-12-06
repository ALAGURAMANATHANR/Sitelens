package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Side-by-side evidence from fresh audits of one primary site and up to three
 * competitors. Each result is independent: one failed site does not hide the others.
 */
public record CompetitorBenchmarkResponse(
        Instant checkedAt,
        List<CompetitorResult> results,
        List<String> limitations) {

    public record CompetitorResult(
            String role,
            String requestedUrl,
            String finalUrl,
            String domain,
            String auditId,
            Instant checkedAt,
            boolean measured,
            Integer seoScore,
            IssueCounts issues,
            CoreWebVitals coreWebVitals,
            List<AiCrawler> aiCrawlers,
            CrawlerSummary aiCrawlerSummary,
            Failure error) {
    }

    public record IssueCounts(int errors, int warnings, int notices, int unavailable) {
    }

    public record CoreWebVitals(String lcp, String cls, String inp, String status, boolean measured) {
    }

    public record AiCrawler(String key, String bot, String engine, String surface, String status,
                            boolean explicit, String rule, String note) {
    }

    public record CrawlerSummary(int allowed, int blocked, int unknown, int total) {
    }

    public record Failure(String code, String message) {
    }
}
