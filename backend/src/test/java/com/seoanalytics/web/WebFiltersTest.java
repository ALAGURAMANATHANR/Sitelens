package com.seoanalytics.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.testsupport.TestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class WebFiltersTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final AppProperties properties = TestProperties.defaults();

    @Test
    void rateLimitAllowsRequestsUnderTheLimitAndBlocksBeyondIt() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(properties, mapper);
        for (int i = 0; i < 10; i++) {
            MockHttpServletResponse response = runFilter(filter, "/api/audits", "POST");
            assertThat(response.getStatus()).isEqualTo(200);
        }
        MockHttpServletResponse blocked = runFilter(filter, "/api/audits", "POST");
        assertThat(blocked.getStatus()).isEqualTo(429);
        assertThat(blocked.getContentAsString()).contains("RATE_LIMITED");
        assertThat(blocked.getHeader("Retry-After")).isNotNull();
    }

    @Test
    void rateLimitBucketsAreIndependent() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(properties, mapper);
        for (int i = 0; i < 10; i++) {
            runFilter(filter, "/api/audits", "POST");
        }
        assertThat(runFilter(filter, "/api/audits", "POST").getStatus()).isEqualTo(429);
        assertThat(runFilter(filter, "/api/keyword-rank", "POST").getStatus()).isEqualTo(200);
    }

    @Test
    void openSeoEndpointsHaveDedicatedTenRequestLimit() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(properties, mapper);
        for (int i = 0; i < 10; i++) {
            assertThat(runFilter(filter, "/api/openseo/domain-overview", "POST").getStatus()).isEqualTo(200);
        }
        assertThat(runFilter(filter, "/api/openseo/domain-overview", "POST").getStatus()).isEqualTo(429);
        assertThat(runFilter(filter, "/api/domain-rating", "POST").getStatus()).isEqualTo(200);
    }

    @Test
    void rateLimitIgnoresNonApiPaths() throws Exception {
        RateLimitFilter filter = new RateLimitFilter(properties, mapper);
        for (int i = 0; i < 5; i++) {
            assertThat(runFilter(filter, "/health", "GET").getStatus()).isEqualTo(200);
        }
    }

    @Test
    void oversizedBodyIsRejectedWith413() throws Exception {
        RequestSizeLimitFilter filter = new RequestSizeLimitFilter(properties, mapper);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/audits");
        String huge = "x".repeat(properties.rateLimit().maxBodyBytes() + 10);
        request.setContent(huge.getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("PAYLOAD_TOO_LARGE");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void bodyWithinLimitIsBufferedAndForwarded() throws Exception {
        RequestSizeLimitFilter filter = new RequestSizeLimitFilter(properties, mapper);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/audits");
        request.setContent("{\"url\":\"https://example.com\"}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
        String forwarded = new String(chain.getRequest().getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertThat(forwarded).contains("example.com");
    }

    private MockHttpServletResponse runFilter(RateLimitFilter filter, String path, String method) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr("203.0.113.9");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
