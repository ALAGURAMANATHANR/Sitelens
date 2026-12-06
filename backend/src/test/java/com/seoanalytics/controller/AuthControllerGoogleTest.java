package com.seoanalytics.controller;

import com.seoanalytics.auth.JwtService;
import com.seoanalytics.auth.RefreshTokenService;
import com.seoanalytics.config.AuthProperties;
import com.seoanalytics.service.AuthService;
import com.seoanalytics.service.EmailVerificationService;
import com.seoanalytics.service.PasswordResetService;
import com.seoanalytics.service.SupabaseGoogleOAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.URI;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthControllerGoogleTest {
    @Test
    void googleSignInRedirectsToSupabaseAuthorization() throws Exception {
        SupabaseGoogleOAuthService googleOAuth = mock(SupabaseGoogleOAuthService.class);
        when(googleOAuth.authorizationUri()).thenReturn(
                URI.create("https://project.supabase.co/auth/v1/authorize?provider=google"));
        AuthController controller = new AuthController(
                mock(AuthService.class),
                mock(RefreshTokenService.class),
                mock(PasswordResetService.class),
                mock(JwtService.class),
                mock(AuthProperties.class),
                mock(EmailVerificationService.class),
                googleOAuth);
        MockMvc mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        mockMvc.perform(get("/api/auth/google"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        "https://project.supabase.co/auth/v1/authorize?provider=google"));
    }
}
