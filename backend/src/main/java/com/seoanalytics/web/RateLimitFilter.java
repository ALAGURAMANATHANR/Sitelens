package com.seoanalytics.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.exception.ErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-client-IP sliding-window rate limiting for the (unauthenticated) public API.
 */
@Component
@Order(1)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int WINDOW_MS = 60_000;
    private static final int DEFAULT_LIMIT = 120;

    private record Window(long startMs, int[] count) {
    }

    private final AppProperties properties;
    private final ObjectMapper objectMapper;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!properties.rateLimit().enabled() || !request.getRequestURI().startsWith("/api")) {
            chain.doFilter(request, response);
            return;
        }

        String bucket = bucketOf(request.getMethod(), request.getRequestURI());
        int limit = limitOf(bucket);
        String key = request.getRemoteAddr() + "|" + bucket;
        long now = System.currentTimeMillis();

        Window window = windows.compute(key, (k, existing) -> {
            if (existing == null || now - existing.startMs() >= WINDOW_MS) {
                return new Window(now, new int[]{1});
            }
            existing.count()[0]++;
            return existing;
        });

        if (window.count()[0] > limit) {
            long retryAfterSeconds = Math.max(1, (WINDOW_MS - (now - window.startMs()) + 999) / 1000);
            response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
            FilterResponses.write(response, objectMapper, ErrorCode.RATE_LIMITED.status().value(),
                    ErrorCode.RATE_LIMITED.name(),
                    "Rate limit exceeded for this endpoint. Try again in " + retryAfterSeconds + " second(s).",
                    request.getRequestURI(),
                    Map.of("limit", limit, "windowSeconds", WINDOW_MS / 1000, "bucket", bucket));
            return;
        }

        if (windows.size() > 10_000) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().startMs() >= WINDOW_MS);
        }
        chain.doFilter(request, response);
    }

    static String bucketOf(String path) {
        return bucketOf("GET", path);
    }

    static String bucketOf(String method, String path) {
        if (path.startsWith("/api/audits")) {
            return "audits";
        }
        if (path.startsWith("/api/ai-visibility")) {
            return "ai-visibility";
        }
        if (path.startsWith("/api/competitors")) {
            return "competitors";
        }
        if (path.startsWith("/api/mcp")) {
            return "mcp";
        }
        if (path.startsWith("/api/domain-rating")) {
            return "domain-rating";
        }
        if (path.startsWith("/api/openseo")) {
            return "openseo";
        }
        if (path.startsWith("/api/security")) {
            return "security";
        }
        if (path.startsWith("/api/keyword-rank")
                || ("POST".equalsIgnoreCase(method) && path.startsWith("/api/keywords/check-now"))) {
            return "keyword-rank";
        }
        return "default";
    }

    private static int limitOf(String bucket) {
        return switch (bucket) {
            case "audits" -> 10;
            case "ai-visibility" -> 20;
            case "competitors" -> 5;
            case "mcp" -> 120;
            case "domain-rating" -> 10;
            case "openseo" -> 10;
            case "security" -> 10;
            case "keyword-rank" -> 20;
            default -> DEFAULT_LIMIT;
        };
    }

    /** Test helper: clears accumulated windows. */
    public void reset() {
        windows.clear();
    }
}
