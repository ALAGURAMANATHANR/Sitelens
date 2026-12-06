package com.seoanalytics.service;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupabaseGoogleOAuthServiceTest {
    @Test
    void buildsSupabaseGoogleAuthorizationUri() {
        SupabaseGoogleOAuthService service = new SupabaseGoogleOAuthService(properties(
                "https://project.supabase.co/", "public-key"), "https://app.example/auth/callback");

        var uri = service.authorizationUri();

        assertThat(uri.getHost()).isEqualTo("project.supabase.co");
        assertThat(uri.getPath()).isEqualTo("/auth/v1/authorize");
        assertThat(uri.getQuery()).contains("provider=google", "redirect_to=https://app.example/auth/callback",
                "apikey=public-key");
    }

    @Test
    void failsClearlyWhenSupabaseOAuthIsNotConfigured() {
        SupabaseGoogleOAuthService service = new SupabaseGoogleOAuthService(properties("", ""), "http://localhost/cb");

        assertThatThrownBy(service::authorizationUri)
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));
    }

    private static AuthProperties properties(String url, String key) {
        return new AuthProperties("", 15, 7, 60,
                new AuthProperties.RateLimit(5, 900, 5, 3600, 3, 3600),
                new AuthProperties.Supabase(url, key, "", ""));
    }
}
