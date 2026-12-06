package com.seoanalytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.support.TestAuthSupport;
import com.seoanalytics.support.TestAuthSupport.AuthenticatedUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end HTTP tests against the real Spring context (H2 + Flyway from
 * {@code database/migrations/}). Product routes require a Bearer access JWT.
 * No outbound network calls are made: invalid inputs are rejected before any fetch.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TestAuthSupport auth;

    @MockBean private JwtDecoder supabaseJwtDecoder;

    private RequestPostProcessor bearer;

    @BeforeEach
    void authenticate() {
        AuthenticatedUser user = auth.createVerifiedUser();
        bearer = auth.bearer(user);
    }

    @Test
    void contextLoadsAndSchemaIsApplied() {
        // Reaching this point proves the application context (including Flyway) started.
    }

    @Test
    void healthEndpointReportsDatabaseReadiness() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void overviewIsZeroedOnAnEmptyDatabase() throws Exception {
        mockMvc.perform(get("/api/overview").with(bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAudits").value(0))
                .andExpect(jsonPath("$.scoreDistribution.length()").value(4))
                .andExpect(jsonPath("$.recentAudits.length()").value(0))
                .andExpect(jsonPath("$.keywordSummary.tracked").value(0))
                .andExpect(jsonPath("$.recentActivity.length()").value(0));
    }

    @Test
    void providersEndpointReportsConfigurationAndEstimateProvenance() throws Exception {
        mockMvc.perform(get("/api/providers").with(bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.providers.length()").value(5))
                .andExpect(jsonPath("$.openai.estimates").value(true))
                .andExpect(jsonPath("$.openai.configured").value(false))
                .andExpect(jsonPath("$.serpApi.estimates").value(false))
                .andExpect(jsonPath("$.serpApi.configured").value(false))
                .andExpect(jsonPath("$.providers[?(@.key=='openai')]").exists())
                .andExpect(jsonPath("$.providers[?(@.key=='dataforseo')]").exists())
                .andExpect(jsonPath("$.providers[?(@.key=='serpapi')]").exists())
                .andExpect(jsonPath("$.providers[?(@.key=='database')].configured").value(true));
    }

    @Test
    void blankAuditUrlIsRejectedWithValidationDetails() throws Exception {
        mockMvc.perform(post("/api/audits").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.error.details.fields.url").exists());
    }

    @Test
    void malformedRequestBodyIsRejected() throws Exception {
        mockMvc.perform(post("/api/audits").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void ssrfUrlsAreRejected() throws Exception {
        mockMvc.perform(post("/api/audits").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://127.0.0.1:8080/admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));

        mockMvc.perform(post("/api/audits").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://169.254.169.254/latest/meta-data/\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));

        mockMvc.perform(post("/api/audits").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"file:///etc/passwd\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));
    }

    @Test
    void securityScanRejectsUnsafeUrlsBeforeFetching() throws Exception {
        mockMvc.perform(post("/api/security/scan").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://127.0.0.1:8080/admin\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));

        mockMvc.perform(post("/api/security/scan").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));
    }

    @Test
    void unknownAuditIdReturns404() throws Exception {
        mockMvc.perform(get("/api/audits/does-not-exist").with(bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void unknownKeywordHistoryReturns404() throws Exception {
        mockMvc.perform(get("/api/keywords/k_0000000000000000/history").with(bearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("NOT_FOUND"));
    }

    @Test
    void invalidHistoryRangeIsRejectedBeforeLookup() throws Exception {
        mockMvc.perform(get("/api/keywords/k_0000000000000000/history").with(bearer)
                        .param("from", "2026-10-16T00:00:00Z")
                        .param("to", "2026-10-15T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.error.message").value(
                        "The history range is invalid: 'from' must be before or equal to 'to'."));
    }

    @Test
    void serpOverviewIsEmptyAndZeroedOnAnEmptyDatabase() throws Exception {
        mockMvc.perform(get("/api/serp/overview").with(bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackedKeywords").value(0))
                .andExpect(jsonPath("$.found").value(0))
                .andExpect(jsonPath("$.notFound").value(0))
                .andExpect(jsonPath("$.unchecked").value(0))
                .andExpect(jsonPath("$.averagePosition").value(nullValue()))
                .andExpect(jsonPath("$.featureBreakdown.length()").value(0))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void checkNowQueuesAndReportsStructuredProviderFailure() throws Exception {
        MvcResult accepted = mockMvc.perform(post("/api/keywords/check-now").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"seo tools\",\"domain\":\"example.com\",\"location\":\"2840\","
                                + "\"language\":\"en\",\"device\":\"Desktop\"}"))
                .andExpect(status().isAccepted())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.jobId").exists())
                .andExpect(jsonPath("$.status").value("QUEUED"))
                .andExpect(jsonPath("$.keywordKey").exists())
                .andReturn();

        String jobId = objectMapper.readTree(accepted.getResponse().getContentAsString())
                .get("jobId").asText();
        JsonNode job = awaitTerminalJob(jobId);

        assertThat(job.get("status").asText()).isEqualTo("FAILED");
        assertThat(job.at("/error/code").asText()).isEqualTo("PROVIDER_NOT_CONFIGURED");
        assertThat(job.at("/error/details/provider").asText()).isEqualTo("serpapi");
    }

    private JsonNode awaitTerminalJob(String jobId) throws Exception {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(5));
        JsonNode job = null;
        while (Instant.now().isBefore(deadline)) {
            MvcResult result = mockMvc.perform(get("/api/keywords/check-now/{jobId}", jobId).with(bearer))
                    .andExpect(status().isOk())
                    .andReturn();
            job = objectMapper.readTree(result.getResponse().getContentAsString());
            String status = job.get("status").asText();
            if ("SUCCEEDED".equals(status) || "FAILED".equals(status)) {
                return job;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Rank-check job did not reach a terminal state: " + job);
    }

    @Test
    void trackedKeywordsListStartsEmpty() throws Exception {
        mockMvc.perform(get("/api/keywords").with(bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray());
    }

    @Test
    void domainRatingWithoutCredentialsReturnsProviderNotConfigured() throws Exception {
        mockMvc.perform(post("/api/domain-rating").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"domain\":\"example.com\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("PROVIDER_NOT_CONFIGURED"))
                .andExpect(jsonPath("$.error.message").value("OpenAI is not configured."))
                .andExpect(jsonPath("$.error.details.provider").value("openai"))
                .andExpect(jsonPath("$.error.details.missingProperties").isArray())
                .andExpect(jsonPath("$.error.details.missingProperties[0]").value("OPENAI_API_KEY"));
    }

    @Test
    void openSeoEndpointsValidateRequestsAndRejectUnsafeHosts() throws Exception {
        mockMvc.perform(post("/api/openseo/domain-overview").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"domain\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"));

        mockMvc.perform(post("/api/openseo/domain-overview").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"domain\":\"127.0.0.1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));

        mockMvc.perform(post("/api/openseo/backlinks").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"domain\":\"127.0.0.1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("URL_NOT_ALLOWED"));

        mockMvc.perform(get("/api/openseo/domain-overview").with(bearer))
                .andExpect(status().isBadRequest());
    }

    @Test
    void keywordRankWithoutCredentialsReturnsProviderNotConfigured() throws Exception {
        mockMvc.perform(post("/api/keyword-rank").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"seo tools\",\"domain\":\"example.com\",\"location\":\"2840\","
                                + "\"language\":\"en\",\"device\":\"Desktop\"}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value("PROVIDER_NOT_CONFIGURED"))
                .andExpect(jsonPath("$.error.message").value("SerpApi is not configured."))
                .andExpect(jsonPath("$.error.details.provider").value("serpapi"))
                .andExpect(jsonPath("$.error.details.missingProperties[0]").value("SERP_API_KEY"));
    }

    @Test
    void invalidBoardIsRejectedWithFieldErrors() throws Exception {
        mockMvc.perform(post("/api/keyword-rank").with(bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"keyword\":\"\",\"domain\":\"\",\"location\":\"\",\"language\":\"\",\"device\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.error.details.fields.keyword").exists());
    }

    @Test
    void auditsListIsPaged() throws Exception {
        mockMvc.perform(get("/api/audits").with(bearer).param("page", "0").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.size").value(5));
    }
}
