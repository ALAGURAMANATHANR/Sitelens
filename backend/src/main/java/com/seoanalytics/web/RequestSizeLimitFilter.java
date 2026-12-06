package com.seoanalytics.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.Set;

/**
 * Rejects request bodies larger than the configured limit (default 64 KB). The body is
 * buffered up to {@code limit + 1} bytes, so memory use stays bounded even when a client
 * omits {@code Content-Length}.
 */
@Component
@Order(2)
public class RequestSizeLimitFilter extends OncePerRequestFilter {

    private static final Set<String> BODY_METHODS = Set.of("POST", "PUT", "PATCH");

    private final AppProperties properties;
    private final ObjectMapper objectMapper;

    public RequestSizeLimitFilter(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!BODY_METHODS.contains(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        int limit = properties.rateLimit().maxBodyBytes();
        long declaredLength = request.getContentLengthLong();
        String path = request.getRequestURI();

        if (declaredLength > limit) {
            reject(response, path, declaredLength, limit);
            return;
        }

        byte[] body = readAtMost(request.getInputStream(), limit + 1);
        if (body.length > limit) {
            reject(response, path, body.length, limit);
            return;
        }
        chain.doFilter(new BufferedBodyRequest(request, body), response);
    }

    private void reject(HttpServletResponse response, String path, long actual, int limit) throws IOException {
        FilterResponses.write(response, objectMapper, ErrorCode.PAYLOAD_TOO_LARGE.status().value(),
                ErrorCode.PAYLOAD_TOO_LARGE.name(),
                "The request body exceeds the allowed size.",
                path,
                Map.of("limitBytes", limit, "receivedBytes", actual));
    }

    private static byte[] readAtMost(InputStream inputStream, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = inputStream.read(buffer)) != -1) {
            int remaining = max - out.size();
            if (remaining <= 0) {
                break;
            }
            out.write(buffer, 0, Math.min(read, remaining));
        }
        return out.toByteArray();
    }

    private static final class BufferedBodyRequest extends HttpServletRequestWrapper {

        private final byte[] body;

        private BufferedBodyRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream source = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return source.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    throw new UnsupportedOperationException("Async reads are not supported.");
                }

                @Override
                public int read() {
                    return source.read();
                }
            };
        }

        @Override
        public long getContentLengthLong() {
            return body.length;
        }

        @Override
        public int getContentLength() {
            return body.length;
        }
    }
}
