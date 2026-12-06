package com.seoanalytics.auth;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Service
public class AuthRateLimitService {
    private record Window(long startedAt, int count) { }

    private final AuthProperties.RateLimit limits;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();

    public AuthRateLimitService(AuthProperties properties) {
        limits = properties.rateLimit();
    }

    public void login(String remoteAddress, String email) {
        check("login", remoteAddress, email, limits.loginAttempts(), limits.loginWindowSeconds());
    }

    public void register(String remoteAddress, String email) {
        check("register", remoteAddress, email, limits.registerAttempts(), limits.registerWindowSeconds());
    }

    public void passwordReset(String remoteAddress, String identifier) {
        check("password-reset", remoteAddress, identifier, limits.resetAttempts(), limits.resetWindowSeconds());
    }

    public void emailVerification(String remoteAddress, String email) {
        check("email-verification", remoteAddress, email, limits.registerAttempts(), limits.registerWindowSeconds());
    }

    private void check(String action, String address, String identifier, int limit, int windowSeconds) {
        long now = System.currentTimeMillis();
        long windowMillis = windowSeconds * 1000L;
        boolean ipExceeded = exceeded(action + "|ip|" + safe(address), limit, windowMillis, now);
        boolean accountExceeded = exceeded(action + "|account|" + sha256(identifier), limit, windowMillis, now);
        if (ipExceeded || accountExceeded) {
            if (calls.incrementAndGet() % 1024 == 0) {
                windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt() >= windowMillis);
            }
            throw new ApiException(ErrorCode.RATE_LIMITED,
                    "Too many authentication attempts. Try again later.",
                    java.util.Map.of("retryAfterSeconds", windowSeconds));
        }
        if (calls.incrementAndGet() % 1024 == 0) {
            windows.entrySet().removeIf(entry -> now - entry.getValue().startedAt() >= windowMillis);
        }
    }

    private boolean exceeded(String key, int limit, long duration, long now) {
        Window window = windows.compute(key, (ignored, current) -> {
            if (current == null || now - current.startedAt() >= duration) return new Window(now, 1);
            return new Window(current.startedAt(), current.count() + 1);
        });
        return window.count() > limit;
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "unknown" : value;
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(safe(value).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable.", error);
        }
    }
}