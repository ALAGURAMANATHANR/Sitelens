package com.seoanalytics;

import com.seoanalytics.support.TestAuthSupport;
import com.seoanalytics.support.TestAuthSupport.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Step A: product SEO routes require JWT; health stays public.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProductApiAuthIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TestAuthSupport auth;

    @MockBean private JwtDecoder supabaseJwtDecoder;

    @Test
    void healthRemainsPublic() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void productRoutesRejectAnonymousCallers() throws Exception {
        mockMvc.perform(get("/api/providers"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(get("/api/audits"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(post("/api/audits")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"https://example.com\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        mockMvc.perform(post("/api/keyword-rank")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"seo\",\"target\":\"example.com\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/overview"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedCallerCanReachProvidersAndValidation() throws Exception {
        AuthenticatedUser user = auth.createVerifiedUser();

        mockMvc.perform(get("/api/providers").with(auth.bearer(user)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers").isArray());

        mockMvc.perform(post("/api/audits").with(auth.bearer(user))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }
}
