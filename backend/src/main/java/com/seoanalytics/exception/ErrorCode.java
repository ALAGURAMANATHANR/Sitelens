package com.seoanalytics.exception;

import org.springframework.http.HttpStatus;

/**
 * Machine-readable error codes exposed by the API. The enum constant names are
 * exactly the codes documented in docs/API.md and each carries its default HTTP status.
 */
public enum ErrorCode {

    INVALID_REQUEST(HttpStatus.BAD_REQUEST),
    URL_NOT_ALLOWED(HttpStatus.BAD_REQUEST),
    UPSTREAM_FETCH_FAILED(HttpStatus.BAD_GATEWAY),
    NOT_FOUND(HttpStatus.NOT_FOUND),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    AUTHENTICATION_REQUIRED(HttpStatus.UNAUTHORIZED),
    AUTHENTICATION_FAILED(HttpStatus.UNAUTHORIZED),
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT),
    VERIFICATION_CODE_INVALID(HttpStatus.UNAUTHORIZED),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE),
    PROVIDER_NOT_CONFIGURED(HttpStatus.SERVICE_UNAVAILABLE),
    PROVIDER_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT),
    PROVIDER_QUOTA_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS),
    PROVIDER_ERROR(HttpStatus.BAD_GATEWAY),
    INTERNAL(HttpStatus.INTERNAL_SERVER_ERROR);

    private final HttpStatus status;

    ErrorCode(HttpStatus status) {
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
