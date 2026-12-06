package com.seoanalytics.auth;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthRateLimitServiceTest {
    @Test
    void throttlesByIpAndAccountIdentifier() {
        AuthProperties properties = new AuthProperties("", 15, 7, 60,
            new AuthProperties.RateLimit(2, 900, 2, 3600, 2, 3600), new AuthProperties.Supabase("", "", "", ""));
        AuthRateLimitService limiter = new AuthRateLimitService(properties);
        limiter.login("192.0.2.1", "user@example.com");
        limiter.login("192.0.2.1", "user@example.com");

        assertThatThrownBy(() -> limiter.login("192.0.2.1", "user@example.com"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.getCode()).isEqualTo(ErrorCode.RATE_LIMITED);
                    assertThat(error.getDetails()).containsEntry("retryAfterSeconds", 900);
                });
    }

        @Test
        void appliesSeparateConfiguredLimitsToRegistrationAndReset() {
        AuthProperties properties = new AuthProperties("", 15, 7, 60,
            new AuthProperties.RateLimit(5, 900, 2, 3600, 1, 1800), new AuthProperties.Supabase("", "", "", ""));
        AuthRateLimitService limiter = new AuthRateLimitService(properties);
        limiter.register("192.0.2.1", "user@example.com");
        limiter.register("192.0.2.2", "user@example.com");
        assertThatThrownBy(() -> limiter.register("192.0.2.3", "user@example.com"))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getCode()).isEqualTo(ErrorCode.RATE_LIMITED));

        limiter.passwordReset("192.0.2.4", "user@example.com");
        assertThatThrownBy(() -> limiter.passwordReset("192.0.2.4", "user@example.com"))
            .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getCode()).isEqualTo(ErrorCode.RATE_LIMITED));
        }
}