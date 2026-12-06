package com.seoanalytics.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.testsupport.TestProperties;
import com.seoanalytics.util.Device;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SerpApi request construction, organic-result parsing and error mapping. No network
 * access is used; the JSON contracts are verified against canned payloads.
 */
class SerpApiClientTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private SerpApiClient client() {
        return new SerpApiClient(TestProperties.withSerpApi(), mapper);
    }

    private static final String SERP_RESPONSE = """
            {
              "search_metadata": { "status": "Success" },
              "organic_results": [
                { "position": 1, "title": "Other", "link": "https://other.com/a", "snippet": "a" },
                { "position": 2, "title": "Example SEO tools", "link": "https://www.example.com/blog/seo-tools", "snippet": "b" },
                { "position": 4, "title": "About", "link": "https://example.com/about", "snippet": "c" }
              ]
            }
            """;

    @Test
    void reportsMeasuredProvenanceAndConfiguration() {
        SerpApiClient configured = client();

        assertThat(configured.isConfigured()).isTrue();
        assertThat(configured.missingProperties()).isEmpty();
        assertThat(configured.providerKey()).isEqualTo("serpapi");
        assertThat(configured.providerName()).isEqualTo("SerpApi");
        assertThat(configured.source()).isEqualTo(ProviderData.SOURCE_SERPAPI);
        assertThat(configured.estimates()).isFalse();
    }

    @Test
    void parsesOrganicResultsAndIgnoresPositionlessEntries() throws Exception {
        JsonNode root = mapper.readTree("""
                {
                  "organic_results": [
                    { "position": 1, "title": "One", "link": "https://one.example/a", "snippet": "first" },
                    { "position": "3", "title": "Three", "link": "https://three.example/b" },
                    { "position": null, "title": "Skip", "link": "https://skip.example" },
                    { "title": "No position", "link": "https://noposition.example" }
                  ]
                }
                """);

        ProviderData.SerpResult result = client().parseOrganicResults(root, 100);

        assertThat(result.depth()).isEqualTo(100);
        assertThat(result.items()).hasSize(2);
        assertThat(result.items().get(0).position()).isEqualTo(1);
        assertThat(result.items().get(0).url()).isEqualTo("https://one.example/a");
        assertThat(result.items().get(0).title()).isEqualTo("One");
        assertThat(result.items().get(0).snippet()).isEqualTo("first");
        assertThat(result.items().get(1).position()).isEqualTo(3);
        assertThat(result.items().get(1).snippet()).isNull();
    }

    @Test
    void usesDisplayedLinkWhenGoogleReturnsRelativeResultUrls() throws Exception {
        JsonNode root = mapper.readTree("""
                {
                  "organic_results": [
                    { "position": 1, "title": "SerpApi", "link": "/goto?url=CAESrelative",
                      "displayed_link": "https://serpapi.com", "snippet": "a" },
                    { "position": 2, "title": "Docs", "link": "/goto?url=CAESrelative",
                      "displayed_link": "https://serpapi.com/docs \u203a API", "snippet": "b" },
                    { "position": 3, "title": "Unknown", "link": "/goto?url=CAESrelative", "snippet": "c" }
                  ]
                }
                """);

        ProviderData.SerpResult result = client().parseOrganicResults(root, 100);

        assertThat(result.items()).hasSize(3);
        assertThat(result.items().get(0).url()).isEqualTo("https://serpapi.com");
        assertThat(result.items().get(1).url()).isEqualTo("https://serpapi.com/docs");
        assertThat(result.items().get(2).url()).isNull();
    }

    @Test
    void missingOrganicResultsReturnsAnEmptyResult() throws Exception {
        ProviderData.SerpResult result = client().parseOrganicResults(mapper.readTree("{}"), 10);

        assertThat(result.items()).isEmpty();
        assertThat(result.depth()).isEqualTo(10);
    }

    @Test
    void extractsStableSerpFeatureKeysFromOrganicAndSurfaceBlocks() throws Exception {
        ProviderData.SerpResult result = client().parseOrganicResults(mapper.readTree("""
                {
                  "featured_snippet": { "title": "Snippet" },
                  "knowledge_graph": { "title": "Panel" },
                  "local_results": [ { "title": "Local" } ],
                  "people_also_ask": [ { "question": "Why?" } ],
                  "images_results": [ { "title": "Image" } ],
                  "video_results": [ { "title": "Video" } ],
                  "shopping_results": [ { "title": "Product" } ],
                  "ai_overview": { "text": "Summary" },
                  "organic_results": [
                    { "position": 1, "title": "One", "link": "https://one.example/a",
                      "sitelinks": { "expanded": [] }, "rich_snippet": { "top": {} } }
                  ]
                }
                """), 100);

        assertThat(result.features()).extracting(ProviderData.SerpFeature::key)
                .containsExactly("featured_snippet", "knowledge_panel", "local_pack", "people_also_ask",
                        "image_pack", "video", "shopping", "ai_overview", "sitelinks", "rich_snippet");
    }

    @Test
    void providerErrorFieldBecomesProviderError() throws Exception {
        assertThatThrownBy(() -> client().parseOrganicResults(
                mapper.readTree("{\"error\":\"Invalid API key\"}"), 10))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.PROVIDER_ERROR));
    }

    @Test
    void malformedPayloadBecomesProviderError() {
        assertThatThrownBy(() -> client().parseOrganicResults(null, 10))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.PROVIDER_ERROR));
    }

    @Test
    void missingKeyFailsWithProviderNotConfigured() {
        SerpApiClient unconfigured = new SerpApiClient(TestProperties.defaults(), mapper);

        assertThat(unconfigured.isConfigured()).isFalse();
        assertThat(unconfigured.missingProperties()).containsExactly("SERP_API_KEY");
        assertThatThrownBy(() -> unconfigured.organicSerp("seo tools", "example.com", "2840", "en",
                Device.DESKTOP, 100))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.code()).isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED);
                    assertThat(api.details()).containsKey("missingProperties");
                });
    }

    @Test
    void buildsGoogleSearchRequestWithLocationLanguageAndCappedResults() {
        URI uri = client().searchUri("seo tools", "2840", "en", Device.DESKTOP, 250);
        Map<String, String> params = Arrays.stream(uri.getRawQuery().split("&"))
                .map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(
                        pair -> URLDecoder.decode(pair[0], StandardCharsets.UTF_8),
                        pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));

        assertThat(uri.getHost()).isEqualTo("serpapi.test");
        assertThat(uri.getPath()).isEqualTo("/search");
        assertThat(params).containsEntry("engine", "google");
        assertThat(params).containsEntry("q", "seo tools");
        assertThat(params).containsEntry("location", "United States");
        assertThat(params).containsEntry("hl", "en");
        assertThat(params).containsEntry("gl", "us");
        assertThat(params).containsEntry("device", "desktop");
        assertThat(params).containsEntry("num", "100");
        assertThat(params).containsEntry("api_key", "test-serpapi-key");
    }

    @Test
    void mapsRejectedKeyToConfigurationErrorAndRateLimitToQuotaError() {
        SerpApiClient client = client();

        assertThatThrownBy(() -> client.throwIfHttpError(401, "{\"error\":\"Invalid API key\"}"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));

        assertThatThrownBy(() -> client.throwIfHttpError(429, "{\"error\":\"Plan limit reached\"}"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_QUOTA_EXCEEDED));
    }

    @Test
    void backlinkSummaryIsExplicitlyUnsupported() {
        assertThatThrownBy(() -> client().backlinkSummary("example.com"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException api = (ApiException) ex;
                    assertThat(api.code()).isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED);
                    assertThat(api.getMessage()).contains("does not provide backlink");
                });
    }

    @Test
    void parsesCompleteOrganicResponse() throws Exception {
        ProviderData.SerpResult result = client().parseOrganicResults(mapper.readTree(SERP_RESPONSE), 100);

        assertThat(result.items()).hasSize(3);
        assertThat(result.items().get(1).url()).isEqualTo("https://www.example.com/blog/seo-tools");
        assertThat(result.items().get(2).position()).isEqualTo(4);
    }
}
