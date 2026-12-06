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
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmailVerificationServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final EmailVerificationCodeRepository codes = mock(EmailVerificationCodeRepository.class);
    private final AuthRateLimitService rateLimit = mock(AuthRateLimitService.class);
    private final PasswordResetEmailSender emailSender = mock(PasswordResetEmailSender.class);
    private final EmailVerificationService service =
            new EmailVerificationService(users, codes, rateLimit, emailSender, 10);

    @Test
    void generatesFourDigitCodesInTheAllowedRange() {
        for (int attempt = 0; attempt < 500; attempt++) {
            String code = EmailVerificationService.generateCode();
            assertThat(code).matches("\\d{4}");
            assertThat(Integer.parseInt(code)).isBetween(0, 9999);
        }
    }

    @Test
    void storesOnlyTheCodeHashAndSendsTheFourDigitCode() {
        UserEntity user = unverifiedUser();
        when(codes.findUnusedForUpdate(user.getId())).thenReturn(List.of());
        when(codes.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.issue(user);

        var saved = org.mockito.ArgumentCaptor.forClass(EmailVerificationCodeEntity.class);
        verify(codes).save(saved.capture());
        assertThat(saved.getValue().getId()).isNotNull();
        assertThat(saved.getValue().getUserId()).isEqualTo(user.getId());
        assertThat(saved.getValue().getCodeHash()).hasSize(64);
        assertThat(saved.getValue().getExpiresAt()).isAfter(Instant.now());
        assertThat(saved.getValue().getCreatedAt()).isNotNull();
        assertThat(saved.getValue().getUpdatedAt()).isEqualTo(saved.getValue().getCreatedAt());
        verify(emailSender).sendVerificationCode(eq(user.getEmail()), org.mockito.ArgumentMatchers.matches("\\d{4}"));
    }

    @Test
    void issueInvalidatesEarlierUnusedCodes() {
        UserEntity user = unverifiedUser();
        EmailVerificationCodeEntity previous =
                new EmailVerificationCodeEntity(UUID.randomUUID(), user.getId(), "old-hash",
                        Instant.now().plusSeconds(60), Instant.now());
        when(codes.findUnusedForUpdate(user.getId())).thenReturn(List.of(previous));
        when(codes.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.issue(user);

        assertThat(previous.getUsedAt()).isNotNull();
    }

    @Test
    void verifiesMatchingUnexpiredCodeAndMarksTheAccountVerified() {
        UserEntity user = unverifiedUser();
        Instant now = Instant.now();
        EmailVerificationCodeEntity code =
                new EmailVerificationCodeEntity(UUID.randomUUID(), user.getId(),
                        RefreshTokenService.hash("0042"), now.plusSeconds(60), now);
        when(users.findByEmailNormalized(user.getEmailNormalized())).thenReturn(Optional.of(user));
        when(codes.findLatestUnusedForUpdate(user.getId())).thenReturn(Optional.of(code));

        service.verify(user.getEmail(), "0042", "192.0.2.1");

        assertThat(user.isEmailVerified()).isTrue();
        assertThat(code.getUsedAt()).isNotNull();
    }

    @Test
    void rejectsIncorrectAndExpiredCodesWithSameClearError() {
        UserEntity user = unverifiedUser();
        Instant now = Instant.now();
        when(users.findByEmailNormalized(user.getEmailNormalized())).thenReturn(Optional.of(user));

        EmailVerificationCodeEntity wrong =
                new EmailVerificationCodeEntity(UUID.randomUUID(), user.getId(),
                        RefreshTokenService.hash("0042"), now.plusSeconds(60), now);
        when(codes.findLatestUnusedForUpdate(user.getId())).thenReturn(Optional.of(wrong));
        assertInvalidCode(() -> service.verify(user.getEmail(), "9999", "192.0.2.2"));

        EmailVerificationCodeEntity expired =
                new EmailVerificationCodeEntity(UUID.randomUUID(), user.getId(),
                        RefreshTokenService.hash("0042"), now.minusSeconds(1), now.minusSeconds(61));
        when(codes.findLatestUnusedForUpdate(user.getId())).thenReturn(Optional.of(expired));
        assertInvalidCode(() -> service.verify(user.getEmail(), "0042", "192.0.2.3"));
    }

    @Test
    void resendIssuesCodeOnlyForUnverifiedAccounts() {
        UserEntity user = unverifiedUser();
        when(users.findByEmailNormalized(user.getEmailNormalized())).thenReturn(Optional.of(user));
        when(codes.findUnusedForUpdate(user.getId())).thenReturn(List.of());
        when(codes.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.resend(user.getEmail(), "192.0.2.4");

        verify(emailSender).sendVerificationCode(eq(user.getEmail()),
                org.mockito.ArgumentMatchers.matches("\\d{4}"));
    }

    @Test
    void resendDoesNotSendCodeForVerifiedAccounts() {
        UserEntity user = new UserEntity(UUID.randomUUID(), "user@example.com", "user@example.com",
                "hash", Instant.now(), true);
        when(users.findByEmailNormalized(user.getEmailNormalized())).thenReturn(Optional.of(user));

        service.resend(user.getEmail(), "192.0.2.5");

        org.mockito.Mockito.verifyNoInteractions(codes, emailSender);
    }

    private static void assertInvalidCode(org.assertj.core.api.ThrowableAssert.ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(ApiException.class, error -> {
            assertThat(error.getCode()).isEqualTo(ErrorCode.VERIFICATION_CODE_INVALID);
            assertThat(error.getMessage()).isEqualTo("Verification code is invalid or expired.");
        });
    }

    private static UserEntity unverifiedUser() {
        return new UserEntity(UUID.randomUUID(), "user@example.com", "user@example.com", "hash", Instant.now(), false);
    }
}
