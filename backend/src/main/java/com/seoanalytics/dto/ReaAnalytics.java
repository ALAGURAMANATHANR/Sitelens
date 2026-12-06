package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * REA analytics attached to domain and audit reports. Valuation and location evidence
 * are independent: either can be unavailable without inventing a substitute value.
 */
public record ReaAnalytics(
        Instant generatedAt,
        String domain,
        ReaValuation valuation,
        String valuationStatus,
        String valuationReason,
        ReaLocationGrade location,
        String locationStatus,
        String locationReason,
        List<String> limitations) {

    public ReaAnalytics {
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }
}
