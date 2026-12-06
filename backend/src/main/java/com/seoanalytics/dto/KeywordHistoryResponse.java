package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

public record KeywordHistoryResponse(
        String keywordKey,
        String keyword,
        String targetDomain,
        Ref location,
        Ref language,
        String device,
        List<Entry> entries) {

    public record Ref(String code, String name) {
    }

    public record Entry(Instant checkedAt, Integer position, boolean found, String provider, String source,
                        int depthChecked, List<SerpFeatureDto> serpFeatures) {
    }
}
