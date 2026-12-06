package com.seoanalytics.dto;

import java.util.List;

/**
 * On-page location readiness for real-estate and local-search use cases. The grade is
 * derived from entity markup, address coverage, service-area signals, contact
 * surfaces and trust evidence found in the fetched HTML.
 */
public record ReaLocationGrade(
        int score,
        String grade,
        String label,
        List<Index> indices,
        List<String> signals,
        List<String> limitations) {

    public ReaLocationGrade {
        indices = indices == null ? List.of() : List.copyOf(indices);
        signals = signals == null ? List.of() : List.copyOf(signals);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }

    /** One weighted component of the overall location grade. */
    public record Index(String key, String label, int score, int weight, String evidence) {
    }
}
