package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Current rank snapshot and SERP feature breakdown for the dashboard. A change is
 * {@code previousPosition - position}; positive means the keyword moved up.
 */
public record SerpOverviewResponse(
        Instant generatedAt,
        int trackedKeywords,
        int found,
        int notFound,
        int unchecked,
        int improved,
        int declined,
        int unchanged,
        Double averagePosition,
        List<FeatureCount> featureBreakdown,
        List<Item> items) {

    public record FeatureCount(String key, String label, int count) {
    }

    public record Item(String keywordKey, String keyword, String targetDomain, Ref location, Ref language,
                       String device, Instant checkedAt, boolean found, Integer position,
                       Integer previousPosition, Integer change, String provider, String source,
                       List<SerpFeatureDto> serpFeatures) {
    }

    public record Ref(String code, String name) {
    }
}
