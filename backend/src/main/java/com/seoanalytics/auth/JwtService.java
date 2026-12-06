package com.seoanalytics.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import jakarta.annotation.PostConstruct;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

@Service
public class JwtService {
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String JWT_HEADER = "{\"alg\":\"HS256\",\"typ\":\"JWT\"}";
    private final AuthProperties properties;
    private final Environment environment;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private SecretKey signingKey;

    @Autowired
    public JwtService(AuthProperties properties, Environment environment, ObjectMapper objectMapper) {
        this(properties, environment, objectMapper, Clock.systemUTC());
    }

    JwtService(AuthProperties properties, Environment environment, ObjectMapper objectMapper, Clock clock) {
        this.properties = properties;
        this.environment = environment;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @PostConstruct
    void initializeKey() {
        String configuredSecret = properties.jwtSecret();
        if (configuredSecret == null || configuredSecret.isBlank()) {
            if (environment.matchesProfiles("prod")) {
                throw new IllegalStateException("APP_JWT_SECRET is required in the prod profile.");
            }
            byte[] generated = new byte[32];
            new SecureRandom().nextBytes(generated);
            signingKey = new SecretKeySpec(generated, HMAC_ALGORITHM);
            return;
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(configuredSecret.trim());
        } catch (IllegalArgumentException error) {
            throw new IllegalStateException("APP_JWT_SECRET must be Base64 encoded.", error);
        }
        if (decoded.length < 32) {
            throw new IllegalStateException("APP_JWT_SECRET must decode to at least 32 bytes.");
        }
        signingKey = new SecretKeySpec(decoded, HMAC_ALGORITHM);
    }

    public String createAccessToken(UserEntity user) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(properties.accessTokenMinutes(), ChronoUnit.MINUTES);
        try {
            String header = encode(objectMapper.writeValueAsBytes(objectMapper.readTree(JWT_HEADER)));
            String payload = encode(objectMapper.writeValueAsBytes(objectMapper.createObjectNode()
                    .put("sub", user.getId().toString())
                    .put("email", user.getEmail())
                    .put("iat", issuedAt.getEpochSecond())
                    .put("exp", expiresAt.getEpochSecond())
                    .put("jti", UUID.randomUUID().toString())));
            String signingInput = header + "." + payload;
            return signingInput + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(sign(signingInput));
        } catch (Exception error) {
            throw new IllegalStateException("Could not create an access token.", error);
        }
    }

    public Claims verify(String token) {
        try {
            String[] parts = token.split("\\.", -1);
            if (parts.length != 3) throw invalidToken();
            JsonNode header = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
            if (!"HS256".equals(header.path("alg").asText())) throw invalidToken();
            String signingInput = parts[0] + "." + parts[1];
            byte[] suppliedSignature = Base64.getUrlDecoder().decode(parts[2]);
            if (!MessageDigest.isEqual(sign(signingInput), suppliedSignature)) throw invalidToken();
            JsonNode payload = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
            long expiresAt = payload.path("exp").asLong(0);
            if (expiresAt <= clock.instant().getEpochSecond()) throw invalidToken();
            UUID userId = UUID.fromString(payload.path("sub").asText());
            String email = payload.path("email").asText();
            if (email.isBlank()) throw invalidToken();
            return new Claims(userId, email, Instant.ofEpochSecond(expiresAt));
        } catch (ApiException error) {
            throw error;
        } catch (Exception error) {
            throw invalidToken();
        }
    }

    private byte[] sign(String value) throws Exception {
        Mac mac = Mac.getInstance(HMAC_ALGORITHM);
        mac.init(signingKey);
        return mac.doFinal(value.getBytes(StandardCharsets.US_ASCII));
    }

    private static String encode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static ApiException invalidToken() {
        return new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Authentication failed.");
    }

    public record Claims(UUID userId, String email, Instant expiresAt) { }
}