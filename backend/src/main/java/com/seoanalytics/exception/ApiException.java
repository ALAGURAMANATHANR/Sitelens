package com.seoanalytics.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

/**
 * Application-level exception carrying an API {@link ErrorCode}, an HTTP status
 * (defaults to the status of the code) and an optional detail payload.
 * Every failure that reaches the {@code GlobalExceptionHandler} as an
 * {@code ApiException} is rendered as the documented error envelope.
 */
public class ApiException extends RuntimeException {

    private final ErrorCode code;
    private final HttpStatus status;
    private final Map<String, Object> details;

    public ApiException(ErrorCode code, String message) {
        this(code, code.status(), message, null, null);
    }

    public ApiException(ErrorCode code, String message, Map<String, Object> details) {
        this(code, code.status(), message, details, null);
    }

    public ApiException(ErrorCode code, String message, Map<String, Object> details, Throwable cause) {
        this(code, code.status(), message, details, cause);
    }

    public ApiException(ErrorCode code, HttpStatus status, String message, Map<String, Object> details, Throwable cause) {
        super(message, cause);
        this.code = code;
        this.status = status;
        this.details = details;
    }

    /** Convenience factory for a {@code 400 INVALID_REQUEST} failure. */
    public static ApiException invalid(String message) {
        return new ApiException(ErrorCode.INVALID_REQUEST, message);
    }

    /** Convenience factory for a {@code 400 INVALID_REQUEST} failure with details. */
    public static ApiException invalid(String message, Map<String, Object> details) {
        return new ApiException(ErrorCode.INVALID_REQUEST, message, details);
    }

    /** Convenience factory for a {@code 404 NOT_FOUND} failure. */
    public static ApiException notFound(String message) {
        return new ApiException(ErrorCode.NOT_FOUND, message);
    }

    /** Convenience factory for a {@code 503 PROVIDER_NOT_CONFIGURED} failure. */
    public static ApiException providerNotConfigured(String message, Map<String, Object> details) {
        return new ApiException(ErrorCode.PROVIDER_NOT_CONFIGURED, message, details);
    }

    public ErrorCode getCode() {
        return code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public Map<String, Object> getDetails() {
        return details;
    }

    /** Alias of {@link #getCode()} used by service/tests shorthand. */
    public ErrorCode code() {
        return code;
    }

    /** Alias of {@link #getDetails()} used by service/tests shorthand. */
    public Map<String, Object> details() {
        return details;
    }
}
