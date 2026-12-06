package com.seoanalytics.service;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@Service
public class SupabaseGoogleOAuthService {
    private final AuthProperties.Supabase supabase;
    private final String redirectUrl;

    public SupabaseGoogleOAuthService(AuthProperties properties,
                                     @Value("${app.auth.supabase.google-redirect-url:http://localhost:5173/auth/callback}")
                                     String redirectUrl) {
        this.supabase = properties.supabase();
        this.redirectUrl = redirectUrl;
    }

    public URI authorizationUri() {
        if (supabase.url() == null || supabase.url().isBlank()
                || supabase.publishableKey() == null || supabase.publishableKey().isBlank()) {
            throw new ApiException(ErrorCode.PROVIDER_NOT_CONFIGURED,
                    "Supabase Google sign-in is not configured.");
        }
        String baseUrl = supabase.url().replaceAll("/+$", "");
        return UriComponentsBuilder.fromUriString(baseUrl)
                .path("/auth/v1/authorize")
                .queryParam("provider", "google")
                .queryParam("redirect_to", redirectUrl)
                .queryParam("apikey", supabase.publishableKey())
                .build()
                .encode()
                .toUri();
    }
}
