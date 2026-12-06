package com.seoanalytics.service;

import com.seoanalytics.auth.AuthRateLimitService;
import com.seoanalytics.auth.PasswordBreachChecker;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.auth.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AuthServiceTest {
    private static final String STRONG_PASSWORD = "Welcome@123!0";

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final PasswordBreachChecker breachChecker = mock(PasswordBreachChecker.class);
    private final AuthRateLimitService rateLimiter = mock(AuthRateLimitService.class);
    private final RefreshTokenService refreshTokens = mock(RefreshTokenService.class);
    private final EmailVerificationService emailVerification = mock(EmailVerificationService.class);
    private final AuthService service =
            new AuthService(users, passwordEncoder, breachChecker, rateLimiter, refreshTokens, emailVerification);

    @Test
    void passwordChangeRejectsWeakPasswords() {
        assertThatThrownBy(() -> service.changePassword(UUID.randomUUID(), "weak-password"))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getCode()).isEqualTo(ErrorCode.INVALID_REQUEST));

        verifyNoInteractions(users, breachChecker, refreshTokens);
    }

    @Test
    void passwordChangeRejectsBreachedPasswords() {
        when(breachChecker.isBreached(STRONG_PASSWORD)).thenReturn(true);

        assertThatThrownBy(() -> service.changePassword(UUID.randomUUID(), STRONG_PASSWORD))
                .isInstanceOfSatisfying(ApiException.class,
                        error -> assertThat(error.getMessage()).contains("known breaches"));

        verifyNoInteractions(users, refreshTokens);
    }

    @Test
    void passwordChangeUpdatesHashAndRevokesExistingRefreshTokens() {
        UUID userId = UUID.randomUUID();
        UserEntity user = new UserEntity(userId, "user@example.com", "user@example.com", "old-hash", Instant.now());
        when(users.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode(STRONG_PASSWORD)).thenReturn("new-hash");

        service.changePassword(userId, STRONG_PASSWORD);

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(refreshTokens).revokeAllForUser(userId);
    }
}
