package com.seoanalytics.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.auth")
public record AuthProperties(String jwtSecret, int accessTokenMinutes, int refreshFamilyDays,
                             int passwordResetMinutes, RateLimit rateLimit, Supabase supabase) {
    public record RateLimit(int loginAttempts, int loginWindowSeconds,
                            int registerAttempts, int registerWindowSeconds,
                            int resetAttempts, int resetWindowSeconds) {
    }

    public record Supabase(String url, String publishableKey, String secretKey, String jwksUrl) {
    }
}