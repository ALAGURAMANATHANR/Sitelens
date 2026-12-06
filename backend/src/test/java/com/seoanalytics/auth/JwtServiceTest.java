package com.seoanalytics.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.entity.auth.UserEntity;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private static final Instant NOW = Instant.parse("2026-11-06T12:00:00Z");
    private static final String SECRET = Base64.getEncoder().encodeToString(new byte[32]);

    @Test
    void issuesAndVerifiesFifteenMinuteAccessToken() {
        JwtService service = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC), new MockEnvironment());
        service.initializeKey();
        UserEntity user = new UserEntity(UUID.randomUUID(), "user@example.com", "user@example.com", "hash", NOW);

        JwtService.Claims claims = service.verify(service.createAccessToken(user));

        assertThat(claims.userId()).isEqualTo(user.getId());
        assertThat(claims.email()).isEqualTo(user.getEmail());
        assertThat(claims.expiresAt()).isEqualTo(NOW.plusSeconds(900));
    }

    @Test
    void rejectsExpiredAccessToken() {
        JwtService issuer = service(SECRET, Clock.fixed(NOW, ZoneOffset.UTC), new MockEnvironment());
        issuer.initializeKey();
        UserEntity user = new UserEntity(UUID.randomUUID(), "user@example.com", "user@example.com", "hash", NOW);
        String token = issuer.createAccessToken(user);
        JwtService verifier = service(SECRET, Clock.fixed(NOW.plusSeconds(901), ZoneOffset.UTC), new MockEnvironment());
        verifier.initializeKey();

        assertThatThrownBy(() -> verifier.verify(token)).hasMessage("Authentication failed.");
    }

    @Test
    void productionRequiresBase64SecretOfAtLeast256Bits() {
        MockEnvironment production = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        JwtService missing = service("", Clock.systemUTC(), production);
        assertThatThrownBy(missing::initializeKey).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("required in the prod profile");

        JwtService shortKey = service(Base64.getEncoder().encodeToString(new byte[31]), Clock.systemUTC(), production);
        assertThatThrownBy(shortKey::initializeKey).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    private static JwtService service(String secret, Clock clock, MockEnvironment environment) {
        AuthProperties properties = new AuthProperties(secret, 15, 7, 60,
            new AuthProperties.RateLimit(5, 900, 5, 3600, 3, 3600),
            new AuthProperties.Supabase("", "", "", ""));
        return new JwtService(properties, environment, new ObjectMapper(), clock);
    }
}