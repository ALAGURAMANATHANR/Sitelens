package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

public record KeywordListResponse(List<Item> items) {

    public record Item(String keywordKey, String keyword, String targetDomain, Ref location, Ref language,
                       String device, Instant lastCheckedAt, Integer lastPosition, Integer previousPosition,
                       Integer change, boolean found, String provider, String source, int depthChecked,
                       List<SerpFeatureDto> serpFeatures) {
    }

    public record Ref(String code, String name) {
    }
}
