package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/** Compact site-health projection of one stored audit for an external agent. */
public record McpSiteHealthResponse(
        String auditId,
        String url,
        String finalUrl,
        Instant checkedAt,
        int seoScore,
        AuditResponse.Summary summary,
        List<AuditResponse.CategoryScore> categories,
        CrawlerSummary aiCrawlers,
        List<Issue> topIssues,
        Endpoints endpoints) {

    public record CrawlerSummary(int allowed, int blocked, int unknown, int total) {
    }

    public record Issue(String id, String label, String priority, String message, String recommendation) {
    }

    public record Endpoints(String auditReport, String brokenLinks) {
    }
}
