package com.seoanalytics.auth;

import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.entity.auth.RefreshTokenEntity;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.auth.RefreshTokenRepository;
import com.seoanalytics.repository.auth.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final RefreshTokenRepository repository;
    private final UserRepository userRepository;
    private final AuthProperties properties;

    public RefreshTokenService(RefreshTokenRepository repository, UserRepository userRepository, AuthProperties properties) {
        this.repository = repository;
        this.userRepository = userRepository;
        this.properties = properties;
    }

    @Transactional
    public Session issue(UserEntity user) {
        Instant now = Instant.now();
        UUID familyId = UUID.randomUUID();
        String rawToken = randomToken();
        Instant expiresAt = now.plus(properties.refreshFamilyDays(), ChronoUnit.DAYS);
        repository.save(new RefreshTokenEntity(UUID.randomUUID(), user.getId(), familyId, hash(rawToken), expiresAt, now));
        return new Session(user, rawToken, expiresAt);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Session rotate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) throw authenticationFailed();
        Instant now = Instant.now();
        RefreshTokenEntity current = repository.findByTokenHashForUpdate(hash(rawToken))
            .orElseThrow(RefreshTokenService::authenticationFailed);
        if (current.getRevokedAt() != null) {
            revokeFamily(current.getFamilyId(), now);
            throw authenticationFailed();
        }
        if (!current.getExpiresAt().isAfter(now)) {
            current.revoke(now, null);
            repository.save(current);
            throw authenticationFailed();
        }

        String replacement = randomToken();
        String replacementHash = hash(replacement);
        current.revoke(now, replacementHash);
        repository.save(current);
        repository.save(new RefreshTokenEntity(UUID.randomUUID(), current.getUserId(), current.getFamilyId(),
                replacementHash, current.getExpiresAt(), now));
        UserEntity user = userRepository.findById(current.getUserId()).orElseThrow(RefreshTokenService::authenticationFailed);
        return new Session(user, replacement, current.getExpiresAt());
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        repository.findByTokenHash(hash(rawToken)).ifPresent(token -> revokeFamily(token.getFamilyId(), Instant.now()));
    }

    @Transactional
    public void revokeAllForUser(UUID userId) {
        Instant now = Instant.now();
        repository.findAllByUserIdAndRevokedAtIsNull(userId).forEach(token -> token.revoke(now, null));
    }

    private void revokeFamily(UUID familyId, Instant now) {
        repository.findAllByFamilyId(familyId).forEach(token -> token.revoke(now, null));
    }

    public static String hash(String rawToken) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("SHA-256 is unavailable.", error);
        }
    }

    private static String randomToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static ApiException authenticationFailed() {
        return new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Authentication failed.");
    }

    public record Session(UserEntity user, String refreshToken, Instant expiresAt) { }
}