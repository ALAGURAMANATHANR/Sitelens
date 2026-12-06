package com.seoanalytics;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.auth.PasswordResetEmailSender;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.entity.auth.PasswordResetTokenEntity;
import com.seoanalytics.entity.auth.RefreshTokenEntity;
import com.seoanalytics.entity.auth.UserEntity;
import com.seoanalytics.repository.auth.PasswordResetTokenRepository;
import com.seoanalytics.repository.auth.RefreshTokenRepository;
import com.seoanalytics.repository.auth.UserRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.clearInvocations;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthIntegrationTest {
    private static final AtomicInteger IPS = new AtomicInteger(1);
    private static final String PASSWORD = "Correct-horse-battery-42!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private UserRepository users;
    @Autowired private RefreshTokenRepository refreshTokens;
    @Autowired private PasswordResetTokenRepository resetTokens;

    @MockBean private PasswordResetEmailSender emailSender;
    @MockBean private JwtDecoder supabaseJwtDecoder;

    @AfterEach
    void resetEmailSender() {
        reset(emailSender);
    }

    @Test
    void registrationLoginAndMeNeverExposeOrLogPasswordHash() throws Exception {
        String email = uniqueEmail();
        Logger logger = (Logger) LoggerFactory.getLogger("com.seoanalytics.service.AuthService");
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);

        MvcResult registration = mockMvc.perform(post("/api/auth/register")
                        .with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.passwordHash").doesNotExist())
                .andReturn();
        UserEntity user = users.findByEmailNormalized(email).orElseThrow();
        String passwordHash = user.getPasswordHash();
        assertThat(passwordHash).startsWith("$argon2id$");
        assertThat(registration.getResponse().getContentAsString()).doesNotContain(passwordHash);
        assertThat(user.isEmailVerified()).isFalse();
        mockMvc.perform(post("/api/auth/login").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", PASSWORD)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.message").value("Verify your email address before signing in."));
        ArgumentCaptor<String> verificationCode = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendVerificationCode(eq(email), verificationCode.capture());
        assertThat(verificationCode.getValue()).matches("\\d{4}");
        mockMvc.perform(post("/api/auth/verify-email").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "code", verificationCode.getValue())))
                .andExpect(status().isNoContent());
        assertThat(users.findByEmailNormalized(email).orElseThrow().isEmailVerified()).isTrue();

        MvcResult login = mockMvc.perform(post("/api/auth/login")
                        .with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isString())
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("HttpOnly"),
                        org.hamcrest.Matchers.containsString("Secure"),
                        org.hamcrest.Matchers.containsString("SameSite=Strict"),
                        org.hamcrest.Matchers.containsString("Path=/api/auth"))))
                .andReturn();
        String accessToken = mapper.readTree(login.getResponse().getContentAsString()).path("accessToken").asText();
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        String wrongPassword = failureMessage(email, "incorrect-password-123", fromNewIp());
        String unknownEmail = failureMessage(uniqueEmail(), PASSWORD, fromNewIp());
        assertThat(wrongPassword).isEqualTo(unknownEmail);
        String logged = logs.list.stream().map(ILoggingEvent::getFormattedMessage).collect(Collectors.joining("\n"));
        assertThat(logged).doesNotContain(PASSWORD, passwordHash);
        logger.detachAppender(logs);
        logs.stop();
    }

    @Test
    void registrationRejectsPasswordsMissingRequiredCharacterClasses() throws Exception {
        mockMvc.perform(post("/api/auth/register").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", uniqueEmail(), "password", "weak-password-123")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.fields.password").value(
                        org.hamcrest.Matchers.containsString("uppercase and lowercase letters")));
    }

    @Test
    void verificationRejectsMalformedCodes() throws Exception {
        mockMvc.perform(post("/api/auth/verify-email").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", "user@example.com", "code", "42")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.details.fields.code").value(
                        org.hamcrest.Matchers.containsString("exactly four digits")));
    }

    @Test
    void resendVerificationUsesGenericResponseForUnknownAccounts() throws Exception {
        mockMvc.perform(post("/api/auth/verify-email/resend").with(fromNewIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", uniqueEmail())))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message").value(
                        "If the account needs verification, a new code will be sent."));
    }

        @Test
        void acceptsSupabaseJwtForMeWithoutRequiringALocalUserRow() throws Exception  {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        Jwt supabaseJwt = Jwt.withTokenValue("supabase-access-token")
            .header("alg", "ES256")
            .issuer("https://wmwrknemjkvnvjqsxwnn.supabase.co/auth/v1")
            .subject(userId.toString())
            .claim("email", "supabase-user@example.com")
            .claim("aud", java.util.List.of("authenticated"))
            .issuedAt(now.minusSeconds(30))
            .expiresAt(now.plusSeconds(300))
            .build();
        org.mockito.Mockito.when(supabaseJwtDecoder.decode("supabase-access-token")).thenReturn(supabaseJwt);

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer supabase-access-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(userId.toString()))
            .andExpect(jsonPath("$.email").value("supabase-user@example.com"))
            .andExpect(jsonPath("$.createdAt").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist());
        }

    @Test
    void refreshRotatesTokenAndReuseRevokesTheFamily() throws Exception {
        String email = uniqueEmail();
        register(email, fromNewIp());
        String originalToken = refreshCookie(login(email, PASSWORD, fromNewIp()));
        String originalHash = RefreshTokenService.hash(originalToken);

        MvcResult rotated = mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", originalToken)))
                .andExpect(status().isOk())
                .andReturn();
        String currentToken = refreshCookie(rotated);
        assertThat(currentToken).isNotEqualTo(originalToken);
        RefreshTokenEntity oldToken = refreshTokens.findByTokenHash(originalHash).orElseThrow();
        assertThat(oldToken.getRevokedAt()).isNotNull();
        assertThat(refreshTokens.findByTokenHash(currentToken).isPresent()).isFalse();

        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", originalToken)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_FAILED"));
        RefreshTokenEntity current = refreshTokens.findByTokenHash(RefreshTokenService.hash(currentToken)).orElseThrow();
        assertThat(current.getRevokedAt()).isNotNull();
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", currentToken)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutRevokesRefreshFamilyAndClearsCookie() throws Exception {
        String email = uniqueEmail();
        register(email, fromNewIp());
        String token = refreshCookie(login(email, PASSWORD, fromNewIp()));

        mockMvc.perform(post("/api/auth/logout").cookie(new Cookie("refresh_token", token)))
                .andExpect(status().isNoContent())
                .andExpect(header().string("Set-Cookie", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("Max-Age=0"),
                        org.hamcrest.Matchers.containsString("HttpOnly"),
                        org.hamcrest.Matchers.containsString("Secure"),
                        org.hamcrest.Matchers.containsString("SameSite=Strict"))));
        assertThat(refreshTokens.findByTokenHash(RefreshTokenService.hash(token)).orElseThrow().getRevokedAt()).isNotNull();
        mockMvc.perform(post("/api/auth/refresh").cookie(new Cookie("refresh_token", token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordResetIsGenericSingleUseAndRevokesSessions() throws Exception {
        String email = uniqueEmail();
        register(email, fromNewIp());
        String refreshToken = refreshCookie(login(email, PASSWORD, fromNewIp()));

        MvcResult unknown = mockMvc.perform(post("/api/auth/password-reset/request").with(fromNewIp())
                        .contentType(MediaType.APPLICATION_JSON).content(json("email", uniqueEmail())))
                .andExpect(status().isAccepted()).andReturn();
        MvcResult known = mockMvc.perform(post("/api/auth/password-reset/request").with(fromNewIp())
                        .contentType(MediaType.APPLICATION_JSON).content(json("email", email)))
                .andExpect(status().isAccepted()).andReturn();
        assertThat(unknown.getResponse().getContentAsString()).isEqualTo(known.getResponse().getContentAsString());
        verify(emailSender, times(1)).sendResetLink(eq(email), org.mockito.ArgumentMatchers.anyString());

        org.mockito.ArgumentCaptor<String> link = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendResetLink(eq(email), link.capture());
        String resetToken = link.getValue().substring(link.getValue().indexOf("token=") + 6);
        PasswordResetTokenEntity stored = resetTokens.findByTokenHash(RefreshTokenService.hash(resetToken)).orElseThrow();
        assertThat(stored.getTokenHash()).isNotEqualTo(resetToken);
        assertThat(Duration.between(Instant.now(), stored.getExpiresAt()).toMinutes()).isBetween(59L, 60L);

        mockMvc.perform(post("/api/auth/password-reset/confirm").with(fromNewIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("token", resetToken, "newPassword", "Another-correct-password-98!")))
                .andExpect(status().isNoContent());
        assertThat(refreshTokens.findByTokenHash(RefreshTokenService.hash(refreshToken)).orElseThrow().getRevokedAt()).isNotNull();
        mockMvc.perform(post("/api/auth/password-reset/confirm").with(fromNewIp())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json("token", resetToken, "newPassword", "Another-correct-password-98!")))
                .andExpect(status().isUnauthorized());
        assertThat(failureMessage(email, PASSWORD, fromNewIp())).isEqualTo("Email or password is incorrect.");
        mockMvc.perform(post("/api/auth/login").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", "Another-correct-password-98!")))
                .andExpect(status().isOk());
    }

    @Test
    void loginRateLimitReturnsRetryAfter() throws Exception {
        String email = uniqueEmail();
        String ip = nextIp();
        for (int attempt = 0; attempt < 5; attempt++) {
            mockMvc.perform(post("/api/auth/login").with(remoteAddress(ip)).contentType(MediaType.APPLICATION_JSON)
                            .content(json("email", email, "password", PASSWORD)))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/auth/login").with(remoteAddress(ip)).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "password", PASSWORD)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
    }

    private String register(String email, RequestPostProcessor remoteAddress) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register").with(remoteAddress)
                        .contentType(MediaType.APPLICATION_JSON).content(json("email", email, "password", PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
        verify(emailSender).sendVerificationCode(eq(email), code.capture());
        mockMvc.perform(post("/api/auth/verify-email").with(fromNewIp()).contentType(MediaType.APPLICATION_JSON)
                        .content(json("email", email, "code", code.getValue())))
                .andExpect(status().isNoContent());
        clearInvocations(emailSender);
        return response;
    }

    private MvcResult login(String email, String password, RequestPostProcessor remoteAddress) throws Exception {
        return mockMvc.perform(post("/api/auth/login").with(remoteAddress)
                        .contentType(MediaType.APPLICATION_JSON).content(json("email", email, "password", password)))
                .andExpect(status().isOk()).andReturn();
    }

    private String failureMessage(String email, String password, RequestPostProcessor remoteAddress) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login").with(remoteAddress)
                        .contentType(MediaType.APPLICATION_JSON).content(json("email", email, "password", password)))
                .andExpect(status().isUnauthorized()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return body.path("error").path("message").asText();
    }

    private String refreshCookie(MvcResult result) {
        String header = result.getResponse().getHeader("Set-Cookie");
        return header.substring(header.indexOf('=') + 1, header.indexOf(';'));
    }

    private String json(String key, String value) throws Exception {
        return mapper.createObjectNode().put(key, value).toString();
    }

    private String json(String firstKey, String firstValue, String secondKey, String secondValue) throws Exception {
        return mapper.createObjectNode().put(firstKey, firstValue).put(secondKey, secondValue).toString();
    }

    private String uniqueEmail() {
        return "auth-" + UUID.randomUUID() + "@example.com";
    }

    private RequestPostProcessor fromNewIp() {
        return remoteAddress(nextIp());
    }

    private static String nextIp() {
        return "192.0.2." + IPS.getAndIncrement();
    }

    private static RequestPostProcessor remoteAddress(String ip) {
        return request -> {
            request.setRemoteAddr(ip);
            return request;
        };
    }
}