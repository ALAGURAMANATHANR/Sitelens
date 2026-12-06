package com.seoanalytics.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.Map;

/**
 * Consistent error envelope: {@code { "error": { "code", "message", "path", "timestamp", "details" } }}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(ErrorBody error) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ErrorBody(String code, String message, String path, Instant timestamp, Map<String, Object> details) {
    }

    public static ApiErrorResponse of(String code, String message, String path, Map<String, Object> details) {
        return new ApiErrorResponse(new ErrorBody(code, message, path, Instant.now(), details));
    }
}
