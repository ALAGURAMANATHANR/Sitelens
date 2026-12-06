package com.seoanalytics.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.dto.ApiErrorResponse;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Map;

/**
 * Writes the standard error envelope from servlet filters (which run outside the
 * {@code @RestControllerAdvice} flow).
 */
final class FilterResponses {

    private FilterResponses() {
    }

    static void write(HttpServletResponse response, ObjectMapper objectMapper, int status, String code, String message,
                      String path, Map<String, Object> details) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        ApiErrorResponse body = ApiErrorResponse.of(code, message, path, details);
        objectMapper.writeValue(response.getWriter(), body);
    }
}
