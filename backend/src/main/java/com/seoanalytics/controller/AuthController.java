package com.seoanalytics.controller;

import com.seoanalytics.auth.AuthPrincipal;
import com.seoanalytics.auth.JwtService;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.dto.auth.AuthUserResponse;
import com.seoanalytics.dto.auth.EmailVerificationRequest;
import com.seoanalytics.dto.auth.EmailVerificationResendRequest;
import com.seoanalytics.dto.auth.LoginRequest;
import com.seoanalytics.dto.auth.MessageResponse;
import com.seoanalytics.dto.auth.PasswordResetConfirmRequest;
import com.seoanalytics.dto.auth.PasswordResetRequest;
import com.seoanalytics.dto.auth.RegisterRequest;
import com.seoanalytics.dto.auth.TokenResponse;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.service.AuthService;
import com.seoanalytics.service.PasswordResetService;
import com.seoanalytics.service.EmailVerificationService;
import com.seoanalytics.service.SupabaseGoogleOAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.net.URI;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private static final String REFRESH_COOKIE = "refresh_token";
    private final AuthService authService;
    private final RefreshTokenService refreshTokens;
    private final PasswordResetService passwordResets;
    private final JwtService jwtService;
    private final AuthProperties properties;
    private final EmailVerificationService emailVerification;
    private final SupabaseGoogleOAuthService googleOAuth;

    public AuthController(AuthService authService, RefreshTokenService refreshTokens,
                          PasswordResetService passwordResets, JwtService jwtService, AuthProperties properties,
                          EmailVerificationService emailVerification, SupabaseGoogleOAuthService googleOAuth) {
        this.authService = authService;
        this.refreshTokens = refreshTokens;
        this.passwordResets = passwordResets;
        this.jwtService = jwtService;
        this.properties = properties;
        this.emailVerification = emailVerification;
        this.googleOAuth = googleOAuth;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthUserResponse> register(@Valid @RequestBody RegisterRequest request,
                                                     HttpServletRequest servletRequest) {
        AuthUserResponse user = authService.register(request.email(), request.password(), servletRequest.getRemoteAddr());
        return ResponseEntity.status(201).body(user);
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody EmailVerificationRequest request,
                                            HttpServletRequest servletRequest) {
        emailVerification.verify(request.email(), request.code(), servletRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email/resend")
    public ResponseEntity<MessageResponse> resendVerificationCode(
            @Valid @RequestBody EmailVerificationResendRequest request,
            HttpServletRequest servletRequest) {
        emailVerification.resend(request.email(), servletRequest.getRemoteAddr());
        return ResponseEntity.accepted().body(new MessageResponse(EmailVerificationService.RESEND_MESSAGE));
    }

    @GetMapping("/google")
    public ResponseEntity<Void> googleSignIn() {
        URI authorizationUri = googleOAuth.authorizationUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(authorizationUri).build();
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request,
                                               HttpServletRequest servletRequest) {
        UserEntity user = authService.authenticate(request.email(), request.password(), servletRequest.getRemoteAddr());
        RefreshTokenService.Session session = refreshTokens.issue(user);
        return tokenResponse(session);
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        return tokenResponse(refreshTokens.rotate(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = REFRESH_COOKIE, required = false) String refreshToken) {
        refreshTokens.revoke(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, clearedCookie().toString()).build();
    }

    @GetMapping("/me")
    public AuthUserResponse me(@AuthenticationPrincipal AuthPrincipal principal) {
        if (principal.supabase()) {
            return new AuthUserResponse(principal.userId(), principal.email(), null);
        }
        return authService.currentUser(principal.userId());
    }

    @PostMapping("/password-reset/request")
    public ResponseEntity<MessageResponse> requestPasswordReset(@Valid @RequestBody PasswordResetRequest request,
                                                                HttpServletRequest servletRequest) {
        passwordResets.request(request.email(), servletRequest.getRemoteAddr());
        return ResponseEntity.accepted().body(new MessageResponse(PasswordResetService.GENERIC_REQUEST_MESSAGE));
    }

    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request,
                                                     HttpServletRequest servletRequest) {
        passwordResets.confirm(request.token(), request.newPassword(), servletRequest.getRemoteAddr());
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<TokenResponse> tokenResponse(RefreshTokenService.Session session) {
        TokenResponse body = new TokenResponse(jwtService.createAccessToken(session.user()), "Bearer",
                Duration.ofMinutes(properties.accessTokenMinutes()).toSeconds(), AuthService.toResponse(session.user()));
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, refreshCookie(session).toString()).body(body);
    }

    private ResponseCookie refreshCookie(RefreshTokenService.Session session) {
        long secondsRemaining = Math.max(0, Duration.between(Instant.now(), session.expiresAt()).toSeconds());
        return ResponseCookie.from(REFRESH_COOKIE, session.refreshToken())
                .httpOnly(true).secure(true).sameSite("Strict").path("/api/auth")
                .maxAge(Duration.ofSeconds(secondsRemaining)).build();
    }

    private ResponseCookie clearedCookie() {
        return ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).secure(true).sameSite("Strict").path("/api/auth")
                .maxAge(Duration.ZERO).build();
    }
}