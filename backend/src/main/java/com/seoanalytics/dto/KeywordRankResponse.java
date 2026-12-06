package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Result of a keyword rank lookup. {@code position} is {@code null} when the domain was not
 * found inside the checked depth; position 0 is never used.
 *
 * <p>{@code source} is {@code dataforseo} for measured results and
 * {@code openai-estimate} for estimates, so the UI can never present an estimate as a
 * measured position. Every history point carries the same provenance label.</p>
 */
public record KeywordRankResponse(
        String keywordKey,
        String keyword,
        String targetDomain,
        Ref location,
        Ref language,
        String device,
        Instant checkedAt,
        boolean found,
        Integer position,
        String positionLabel,
        Integer previousPosition,
        Integer change,
        int depthChecked,
        Result result,
        List<SerpFeatureDto> serpFeatures,
        String provider,
        String source,
        boolean fallbackUsed,
        String freshness,
        List<HistoryPoint> history) {

    public record Ref(String code, String name) {
    }

    public record Result(String url, String title, String snippet) {
    }

    public record HistoryPoint(Instant checkedAt, Integer position, boolean found, String source) {
    }
}
