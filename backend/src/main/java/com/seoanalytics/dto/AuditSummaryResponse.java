package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

public record AuditSummaryResponse(
        String id,
        String url,
        int seoScore,
        int criticalCount,
        int warningCount,
        Instant checkedAt) {

    public record Page(List<AuditSummaryResponse> items, int page, int size, long total) {
    }
}
