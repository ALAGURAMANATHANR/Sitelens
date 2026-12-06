package com.seoanalytics.dto;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Lifecycle view of an asynchronous rank check. The synchronous
 * {@code POST /api/keyword-rank} endpoint remains available for clients that need an
 * immediate result.
 */
public record KeywordCheckJobResponse(
        UUID jobId,
        String status,
        String keywordKey,
        Instant createdAt,
        Instant startedAt,
        Instant completedAt,
        KeywordRankResponse result,
        JobError error) {

    /** Structured failure retained for the polling client. */
    public record JobError(String code, String message, Map<String, Object> details) {
    }
}
