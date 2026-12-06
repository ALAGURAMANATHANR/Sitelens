package com.seoanalytics.service;

import com.seoanalytics.auth.AuthRateLimitService;
import com.seoanalytics.auth.PasswordBreachChecker;
import com.seoanalytics.auth.PasswordResetEmailSender;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.auth.StrongPasswordPolicy;
import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.entity.auth.PasswordResetTokenEntity;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.auth.PasswordResetTokenRepository;
import com.seoanalytics.repository.auth.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.UUID;

@Service
public class PasswordResetService {
    private static final SecureRandom RANDOM = new SecureRandom();
    public static final String GENERIC_REQUEST_MESSAGE =
            "If an account exists for that email, password reset instructions will be sent.";

    private final UserRepository userRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordBreachChecker breachChecker;
    private final AuthRateLimitService rateLimiter;
    private final RefreshTokenService refreshTokens;
    private final PasswordResetEmailSender emailSender;
    private final AuthProperties properties;

    public PasswordResetService(UserRepository userRepository, PasswordResetTokenRepository tokenRepository,
                                PasswordEncoder passwordEncoder, PasswordBreachChecker breachChecker,
                                AuthRateLimitService rateLimiter, RefreshTokenService refreshTokens,
                                PasswordResetEmailSender emailSender, AuthProperties properties) {
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.breachChecker = breachChecker;
        this.rateLimiter = rateLimiter;
        this.refreshTokens = refreshTokens;
        this.emailSender = emailSender;
        this.properties = properties;
    }

    @Transactional
    public void request(String email, String remoteAddress) {
        String normalizedEmail = AuthService.normalizeEmail(email);
        rateLimiter.passwordReset(remoteAddress, normalizedEmail);
        userRepository.findByEmailNormalized(normalizedEmail).ifPresent(user -> {
            Instant now = Instant.now();
            tokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId()).forEach(token -> token.markUsed(now));
            String rawToken = newToken();
            tokenRepository.save(new PasswordResetTokenEntity(UUID.randomUUID(), user.getId(),
                    RefreshTokenService.hash(rawToken), now.plus(properties.passwordResetMinutes(), ChronoUnit.MINUTES), now));
            emailSender.sendResetLink(user.getEmail(), "/reset-password?token=" + rawToken);
        });
    }

    @Transactional
    public void confirm(String rawToken, String newPassword, String remoteAddress) {
        rateLimiter.passwordReset(remoteAddress, rawToken);
        PasswordResetTokenEntity token = tokenRepository.findByTokenHash(RefreshTokenService.hash(rawToken))
                .orElseThrow(PasswordResetService::invalidReset);
        Instant now = Instant.now();
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) throw invalidReset();
        StrongPasswordPolicy.requireStrong(newPassword);
        if (breachChecker.isBreached(newPassword)) {
            throw ApiException.invalid("Choose a password that has not appeared in known breaches.");
        }
        UserEntity user = userRepository.findById(token.getUserId()).orElseThrow(PasswordResetService::invalidReset);
        user.changePasswordHash(passwordEncoder.encode(newPassword), now);
        token.markUsed(now);
        refreshTokens.revokeAllForUser(user.getId());
    }

    private static String newToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static ApiException invalidReset() {
        return new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Password reset token is invalid or expired.");
    }
}