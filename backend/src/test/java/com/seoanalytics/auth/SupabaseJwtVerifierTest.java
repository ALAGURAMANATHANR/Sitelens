package com.seoanalytics.auth;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SupabaseJwtVerifierTest {
    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private final SupabaseJwtVerifier verifier = new SupabaseJwtVerifier(decoder);

    @Test
    void mapsValidatedSupabaseClaimsIntoAnExternalPrincipal() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Jwt jwt = Jwt.withTokenValue("verified-token")
                .header("alg", "ES256")
                .issuer("https://project.supabase.co/auth/v1")
                .subject(userId.toString())
                .claim("email", "user@example.com")
                .claim("aud", List.of("authenticated"))
                .issuedAt(now.minusSeconds(30))
                .expiresAt(now.plusSeconds(300))
                .build();
        when(decoder.decode("verified-token")).thenReturn(jwt);

        var claims = verifier.verify("verified-token").orElseThrow();

        assertThat(claims.userId()).isEqualTo(userId);
        assertThat(claims.email()).isEqualTo("user@example.com");
    }

    @Test
    void rejectsTokensThatTheJwksDecoderCannotValidate() {
        when(decoder.decode("bad-token")).thenThrow(new JwtException("invalid signature"));

        assertThat(verifier.verify("bad-token")).isEmpty();
    }
}