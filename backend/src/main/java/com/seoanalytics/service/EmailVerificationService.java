package com.seoanalytics.service;

import com.seoanalytics.auth.AuthRateLimitService;
import com.seoanalytics.auth.PasswordResetEmailSender;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.entity.auth.EmailVerificationCodeEntity;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.auth.EmailVerificationCodeRepository;
import com.seoanalytics.repository.auth.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.UUID;

@Service
public class EmailVerificationService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID_CODE_MESSAGE = "Verification code is invalid or expired.";
    public static final String RESEND_MESSAGE =
            "If the account needs verification, a new code will be sent.";

    private final UserRepository userRepository;
    private final EmailVerificationCodeRepository codeRepository;
    private final AuthRateLimitService rateLimiter;
    private final PasswordResetEmailSender emailSender;
    private final long expiryMinutes;

    public EmailVerificationService(UserRepository userRepository,
                                    EmailVerificationCodeRepository codeRepository,
                                    AuthRateLimitService rateLimiter,
                                    PasswordResetEmailSender emailSender,
                                    @Value("${app.auth.email-verification-minutes:10}") long expiryMinutes) {
        this.userRepository = userRepository;
        this.codeRepository = codeRepository;
        this.rateLimiter = rateLimiter;
        this.emailSender = emailSender;
        this.expiryMinutes = expiryMinutes;
    }

    @Transactional
    public void issue(UserEntity user) {
        Instant now = Instant.now();
        codeRepository.findUnusedForUpdate(user.getId()).forEach(code -> code.markUsed(now));
        String code = generateCode();
        codeRepository.save(new EmailVerificationCodeEntity(UUID.randomUUID(), user.getId(),
                RefreshTokenService.hash(code), now.plus(expiryMinutes, ChronoUnit.MINUTES), now));
        emailSender.sendVerificationCode(user.getEmail(), code);
    }

    @Transactional
    public void verify(String email, String code, String remoteAddress) {
        String normalizedEmail = AuthService.normalizeEmail(email);
        rateLimiter.emailVerification(remoteAddress, normalizedEmail);
        UserEntity user = userRepository.findByEmailNormalized(normalizedEmail)
                .orElseThrow(EmailVerificationService::invalidCode);
        if (user.isEmailVerified()) {
            throw invalidCode();
        }
        EmailVerificationCodeEntity savedCode = codeRepository.findLatestUnusedForUpdate(user.getId())
                .orElseThrow(EmailVerificationService::invalidCode);
        Instant now = Instant.now();
        if (!savedCode.getExpiresAt().isAfter(now)
                || !savedCode.getCodeHash().equals(RefreshTokenService.hash(code))) {
            throw invalidCode();
        }
        savedCode.markUsed(now);
        user.markEmailVerified(now);
    }

    @Transactional
    public void resend(String email, String remoteAddress) {
        String normalizedEmail = AuthService.normalizeEmail(email);
        rateLimiter.emailVerification(remoteAddress, normalizedEmail);
        Optional<UserEntity> user = userRepository.findByEmailNormalized(normalizedEmail);
        user.filter(account -> !account.isEmailVerified()).ifPresent(this::issue);
    }

    static String generateCode() {
        return "%04d".formatted(RANDOM.nextInt(10_000));
    }

    private static ApiException invalidCode() {
        return new ApiException(ErrorCode.VERIFICATION_CODE_INVALID, INVALID_CODE_MESSAGE);
    }
}
