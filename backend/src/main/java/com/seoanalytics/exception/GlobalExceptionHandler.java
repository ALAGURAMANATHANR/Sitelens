package com.seoanalytics.exception;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.seoanalytics.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Renders every failure as the documented error envelope. Unexpected exceptions are
 * logged with a correlation id and converted into a generic 500 without leaking
 * stack traces, secrets or internal messages.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String GENERIC_MESSAGE = "An unexpected error occurred.";

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ApiErrorResponse> handleApiException(ApiException ex, HttpServletRequest request) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("api-error code={} status={} path={} message={}", ex.getCode(), ex.getStatus().value(),
                    request.getRequestURI(), ex.getMessage(), ex);
        } else {
            log.warn("api-error code={} status={} path={} message={}", ex.getCode(), ex.getStatus().value(),
                    request.getRequestURI(), ex.getMessage());
        }
        ResponseEntity<ApiErrorResponse> response = build(ex.getCode().name(), ex.getStatus(), ex.getMessage(), request, ex.getDetails());
        Object retryAfter = ex.getDetails() == null ? null : ex.getDetails().get("retryAfterSeconds");
        if (ex.getCode() == ErrorCode.RATE_LIMITED && retryAfter != null) {
            return ResponseEntity.status(ex.getStatus()).header(HttpHeaders.RETRY_AFTER, retryAfter.toString())
                .body(response.getBody());
        }
        return response;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(MethodArgumentNotValidException ex,
                                                             HttpServletRequest request) {
        Map<String, Object> fields = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            fields.merge(fieldError.getField(), message(fieldError), (first, second) -> first + "; " + second);
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("fields", fields);
        log.warn("validation-error path={} fields={}", request.getRequestURI(), fields.keySet());
        return build(ErrorCode.INVALID_REQUEST.name(), HttpStatus.BAD_REQUEST,
                "Request validation failed.", request, details);
    }

    @ExceptionHandler({
            HttpRequestMethodNotSupportedException.class,
            HttpMessageNotReadableException.class,
            MissingServletRequestParameterException.class,
            MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiErrorResponse> handleBadRequest(Exception ex, HttpServletRequest request) {
        log.warn("bad-request path={} type={} message={}", request.getRequestURI(), ex.getClass().getSimpleName(),
                ex.getMessage());
        String message = ex instanceof HttpMessageNotReadableException
                ? "Request body is missing or malformed."
                : "The request could not be processed.";
        return build(ErrorCode.INVALID_REQUEST.name(), HttpStatus.BAD_REQUEST, message, request, null);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ApiErrorResponse> handleNotFound(Exception ex, HttpServletRequest request) {
        log.warn("not-found path={}", request.getRequestURI());
        return build(ErrorCode.NOT_FOUND.name(), HttpStatus.NOT_FOUND, "Resource not found.", request, null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request) {
        String correlationId = UUID.randomUUID().toString();
        log.error("unexpected-error correlationId={} path={}", correlationId, request.getRequestURI(), ex);
        return build(ErrorCode.INTERNAL.name(), HttpStatus.INTERNAL_SERVER_ERROR, GENERIC_MESSAGE, request,
                Map.of("correlationId", correlationId));
    }

    private ResponseEntity<ApiErrorResponse> build(String code, HttpStatus status, String message,
            HttpServletRequest request, Map<String, Object> details) {
        ApiErrorResponse body = ApiErrorResponse.of(code, message, request.getRequestURI(), details);
        return ResponseEntity.status(status).body(body);
    }

    private static String message(FieldError fieldError) {
        String message = fieldError.getDefaultMessage();
        return message == null || message.isBlank() ? "is invalid" : message;
    }
}
