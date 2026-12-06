package com.seoanalytics.service;

import com.seoanalytics.auth.AuthRateLimitService;
import com.seoanalytics.auth.PasswordBreachChecker;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.auth.StrongPasswordPolicy;
import com.seoanalytics.dto.auth.AuthUserResponse;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.auth.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private static final String GENERIC_LOGIN_FAILURE = "Email or password is incorrect.";
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordBreachChecker breachChecker;
    private final AuthRateLimitService rateLimiter;
    private final RefreshTokenService refreshTokens;
    private final EmailVerificationService emailVerification;
    private final String dummyPasswordHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       PasswordBreachChecker breachChecker, AuthRateLimitService rateLimiter,
                       RefreshTokenService refreshTokens, EmailVerificationService emailVerification) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.breachChecker = breachChecker;
        this.rateLimiter = rateLimiter;
        this.refreshTokens = refreshTokens;
        this.emailVerification = emailVerification;
        dummyPasswordHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public AuthUserResponse register(String email, String rawPassword, String remoteAddress) {
        String normalizedEmail = normalizeEmail(email);
        rateLimiter.register(remoteAddress, normalizedEmail);
        checkPassword(rawPassword);
        if (userRepository.existsByEmailNormalized(normalizedEmail)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED, "Unable to register with these details.");
        }
        Instant now = Instant.now();
        UserEntity user = userRepository.save(new UserEntity(UUID.randomUUID(), email.trim(), normalizedEmail,
                passwordEncoder.encode(rawPassword), now, false));
        emailVerification.issue(user);
        return toResponse(user);
    }

    @Transactional(readOnly = true)
    public UserEntity authenticate(String email, String rawPassword, String remoteAddress) {
        String normalizedEmail = normalizeEmail(email);
        rateLimiter.login(remoteAddress, normalizedEmail);
        UserEntity user = userRepository.findByEmailNormalized(normalizedEmail).orElse(null);
        String passwordHash = user == null ? dummyPasswordHash : user.getPasswordHash();
        boolean matches = passwordEncoder.matches(rawPassword, passwordHash);
        if (user == null || !matches) {
            throw new ApiException(ErrorCode.AUTHENTICATION_FAILED, GENERIC_LOGIN_FAILURE);
        }
        if (!user.isEmailVerified()) {
            throw new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Verify your email address before signing in.");
        }
        return user;
    }

    @Transactional(readOnly = true)
    public AuthUserResponse currentUser(UUID userId) {
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Authentication failed."));
        return toResponse(user);
    }

    @Transactional
    public void changePassword(UUID userId, String newPassword) {
        checkPassword(newPassword);
        UserEntity user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.AUTHENTICATION_FAILED, "Authentication failed."));
        user.changePasswordHash(passwordEncoder.encode(newPassword), Instant.now());
        refreshTokens.revokeAllForUser(userId);
    }

    private void checkPassword(String password) {
        StrongPasswordPolicy.requireStrong(password);
        if (breachChecker.isBreached(password)) {
            throw ApiException.invalid("Choose a password that has not appeared in known breaches.");
        }
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    public static AuthUserResponse toResponse(UserEntity user) {
        return new AuthUserResponse(user.getId(), user.getEmail(), user.getCreatedAt());
    }
}