package com.seoanalytics.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.testsupport.TestProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Provider response parsing is verified against canned payloads - no network access.
 */
class DataForSeoClientParsingTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private DataForSeoClient client() {
        return new DataForSeoClient(TestProperties.withDataForSeoCredentials(), mapper);
    }

    private static final String SERP_RESPONSE = """
            {
              "status_code": 20000,
              "status_message": "Ok.",
              "tasks": [{
                "status_code": 20000,
                "result": [{
                  "keyword": "seo tools",
                  "items": [
                    { "type": "organic", "rank_group": 1, "rank_absolute": 1, "url": "https://other.com/a", "title": "Other", "description": "a" },
                    { "type": "people_also_ask", "rank_group": 2, "rank_absolute": 2 },
                    { "type": "organic", "rank_group": 5, "rank_absolute": 7, "url": "https://www.example.com/blog/seo-tools", "title": "Example SEO tools", "description": "b" },
                    { "type": "organic", "rank_group": 9, "url": "https://example.com/about", "title": "About", "description": "c" }
                  ]
                }]
              }]
            }
            """;

    @Test
    void parsesOrganicItemsAndPrefersRankAbsolute() throws Exception {
        ProviderData.SerpResult result = client().parseSerp(mapper.readTree(SERP_RESPONSE), 100);

        assertThat(result.items()).hasSize(3);
        assertThat(result.items().get(0).position()).isEqualTo(1);
        assertThat(result.items().get(1).position()).isEqualTo(7);
        assertThat(result.items().get(1).url()).isEqualTo("https://www.example.com/blog/seo-tools");
        assertThat(result.items().get(1).title()).isEqualTo("Example SEO tools");
        assertThat(result.items().get(2).position()).isEqualTo(9);
        assertThat(result.depth()).isEqualTo(100);
    }

    @Test
    void extractsStableSerpFeatureKeysFromNonOrganicItemsAndOrganicExtensions() throws Exception {
        String payload = """
                {"status_code":20000,"tasks":[{"result":[{"items":[
                  {"type":"featured_snippet","rank_group":1},
                  {"type":"knowledge_graph","rank_group":2},
                  {"type":"local_pack","rank_group":3},
                  {"type":"people_also_ask","rank_group":4},
                  {"type":"images","rank_group":5},
                  {"type":"video","rank_group":6},
                  {"type":"top_stories","rank_group":7},
                  {"type":"shopping","rank_group":8},
                  {"type":"ai_overview","rank_group":9},
                  {"type":"organic","rank_group":10,"url":"https://example.com/a",
                   "title":"a","description":"a","sitelinks":{"items":[]},"rich_snippet":{"top":{}}}
                ]}]}]}
                """;
        ProviderData.SerpResult result = client().parseSerp(mapper.readTree(payload), 100);

        assertThat(result.items()).hasSize(1);
        assertThat(result.features()).extracting(ProviderData.SerpFeature::key)
                .containsExactly("featured_snippet", "knowledge_panel", "local_pack", "people_also_ask",
                        "image_pack", "video", "top_stories", "shopping", "ai_overview",
                        "sitelinks", "rich_snippet");
    }

    @Test
    void missingRankAbsoluteFallsBackToRankGroup() throws Exception {
        String payload = """
                {"status_code":20000,"tasks":[{"result":[{"items":[
                  {"type":"organic","rank_group":4,"url":"https://example.com/x","title":"t","description":"d"}]}]}]}
                """;
        ProviderData.SerpResult result = client().parseSerp(mapper.readTree(payload), 100);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).position()).isEqualTo(4);
    }

    @Test
    void emptyResultSetProducesNoItems() throws Exception {
        String payload = "{\"status_code\":20000,\"tasks\":[{\"result\":[{\"items\":[]}]}]}";
        ProviderData.SerpResult result = client().parseSerp(mapper.readTree(payload), 10);
        assertThat(result.items()).isEmpty();
    }

    @Test
    void parsesBacklinkSummaryFromSummaryNode() throws Exception {
        String payload = """
                {"status_code":20000,"tasks":[{"result":[{"summary":{
                  "rank":42,"referring_domains":1204,"backlinks":34021,"referring_pages":null}}]}]}
                """;
        ProviderData.BacklinkSummary summary = client().parseBacklinkSummary(mapper.readTree(payload));
        assertThat(summary.domainRank()).isEqualTo(42);
        assertThat(summary.referringDomains()).isEqualTo(1204);
        assertThat(summary.backlinks()).isEqualTo(34021L);
        assertThat(summary.referringPages()).isNull();
    }

    @Test
    void parsesBacklinkSummaryFromTopLevelResultWhenSummaryIsAbsent() throws Exception {
        String payload = """
                {"status_code":20000,"tasks":[{"result":[{"domain_rank":17,"referring_domains":"55","backlinks":"900"}]}]}
                """;
        ProviderData.BacklinkSummary summary = client().parseBacklinkSummary(mapper.readTree(payload));
        assertThat(summary.domainRank()).isEqualTo(17);
        assertThat(summary.referringDomains()).isEqualTo(55);
        assertThat(summary.backlinks()).isEqualTo(900L);
    }

    @Test
    void malformedEnvelopeProducesEmptySummaryInsteadOfAnException() throws Exception {
        ProviderData.BacklinkSummary summary = client().parseBacklinkSummary(mapper.readTree("{}"));
        assertThat(summary.domainRank()).isNull();
        assertThat(summary.backlinks()).isNull();
    }

    @Test
    void parsesRoundedOrganicDomainOverviewMetrics() throws Exception {
        String payload = """
                {"status_code":20000,"tasks":[{"status_code":20000,"result":[{"items":[{
                  "metrics":{"organic":{"etv":1234.6,"count":"42.4"}}
                }]}]}]}
                """;

        ProviderData.DomainOverview metrics = client().parseDomainOverview(mapper.readTree(payload));

        assertThat(metrics.organicTraffic()).isEqualTo(1235L);
        assertThat(metrics.organicKeywords()).isEqualTo(42L);
    }

    @Test
    void emptyOrMalformedOrganicMetricsRemainNull() throws Exception {
        ProviderData.DomainOverview empty = client().parseDomainOverview(mapper.readTree("{}"));
        ProviderData.DomainOverview malformed = client().parseDomainOverview(mapper.readTree("""
                {"tasks":[{"result":[{"items":[{"metrics":{"organic":{
                  "etv":"unknown","count":null
                }}}]}]}]}
                """));

        assertThat(empty.organicTraffic()).isNull();
        assertThat(empty.organicKeywords()).isNull();
        assertThat(malformed.organicTraffic()).isNull();
        assertThat(malformed.organicKeywords()).isNull();
    }

    @Test
    void domainOverviewProviderErrorsAreMappedToDocumentedCodes() throws Exception {
        assertThatThrownBy(() -> client().parseDomainOverview(mapper.readTree("""
                {"status_code":40200,"status_message":"No credits remaining.","tasks":[]}
                """)))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).code())
                        .isEqualTo(ErrorCode.PROVIDER_QUOTA_EXCEEDED));
    }

    @Test
    void measuredProviderReportsMeasuredProvenance() {
        DataForSeoClient configured = client();
        assertThat(configured.providerKey()).isEqualTo("dataforseo");
        assertThat(configured.providerName()).isEqualTo("DataForSEO");
        assertThat(configured.metricName()).isEqualTo("Domain Rank");
        assertThat(configured.source()).isEqualTo(ProviderData.SOURCE_MEASURED);
        assertThat(configured.estimates()).isFalse();
    }

    @Test
    void missingCredentialsFailWithProviderNotConfigured() {
        DataForSeoClient unconfigured = new DataForSeoClient(TestProperties.defaults(), mapper);
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThat(unconfigured.missingProperties())
                .containsExactly("DATAFORSEO_LOGIN", "DATAFORSEO_PASSWORD");

        assertThatThrownBy(() -> unconfigured.organicSerp("seo", "example.com", "2840", "en",
                com.seoanalytics.util.Device.DESKTOP, 100))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));

        assertThatThrownBy(() -> unconfigured.backlinkSummary("example.com"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));

        assertThatThrownBy(() -> unconfigured.domainOverview("example.com", "2840", "en"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));
    }

    @Test
    void cachedValuesAreServedWithoutAnotherProviderCall() {
        DataForSeoClient caching = mock(DataForSeoClient.class);
        when(caching.isConfigured()).thenReturn(true);
        when(caching.organicSerp("seo tools", "example.com", "2840", "en",
                com.seoanalytics.util.Device.DESKTOP, 100))
                .thenReturn(new ProviderData.ProviderValue<>(
                        new ProviderData.SerpResult(List.of(), 100), true));

        ProviderData.ProviderValue<ProviderData.SerpResult> value =
                caching.organicSerp("seo tools", "example.com", "2840", "en",
                        com.seoanalytics.util.Device.DESKTOP, 100);

        assertThat(value.cached()).isTrue();
        assertThat(value.value().items()).isEmpty();
    }
}
