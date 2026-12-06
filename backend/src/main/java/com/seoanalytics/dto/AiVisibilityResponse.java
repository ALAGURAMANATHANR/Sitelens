package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Prompt and brand evidence for AI search, plus the crawler permissions that can be
 * verified from the site's own {@code robots.txt}. Live answer citations are only
 * reported when a configured provider actually supplies them.
 */
public record AiVisibilityResponse(
        String requestedUrl,
        String finalUrl,
        Instant checkedAt,
        Brand brand,
        int readinessScore,
        List<Signal> readinessSignals,
        List<CrawlerAccess> crawlers,
        List<Prompt> prompts,
        Measurement measurement,
        List<String> limitations) {

    public record Brand(String name, String domain, String source, MentionCounts mentions,
                        List<String> signals) {
    }

    public record MentionCounts(int title, int description, int h1, int headings, int body) {
    }

    public record Signal(String label, boolean present, String detail) {
    }

    public record CrawlerAccess(String key, String bot, String engine, String surface, String status,
                                boolean explicit, String rule, String note) {
    }

    public record Prompt(String id, String prompt, String intent, List<String> sourceSignals,
                         List<Citation> citations) {
    }

    public record Citation(String engine, String status, String answerUrl, String citedUrl,
                           String reason) {
    }

    public record Measurement(String status, String summary, List<EngineStatus> engines) {
    }

    public record EngineStatus(String key, String label, String status, String reason) {
    }
}
