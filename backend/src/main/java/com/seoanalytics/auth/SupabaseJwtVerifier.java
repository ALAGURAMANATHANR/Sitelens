package com.seoanalytics.auth;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
public class SupabaseJwtVerifier {
    private final JwtDecoder decoder;

    public SupabaseJwtVerifier(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    public Optional<Claims> verify(String token) {
        try {
            Jwt jwt = decoder.decode(token);
            UUID userId = UUID.fromString(jwt.getSubject());
            String email = jwt.getClaimAsString("email");
            if (email == null || email.isBlank()) return Optional.empty();
            return Optional.of(new Claims(userId, email));
        } catch (RuntimeException error) {
            return Optional.empty();
        }
    }

    public record Claims(UUID userId, String email) { }
}