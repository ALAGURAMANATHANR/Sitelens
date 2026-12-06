package com.seoanalytics.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.testsupport.TestProperties;
import com.seoanalytics.util.Device;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * OpenAI estimate parsing and configuration tests. No network calls are made: the
 * HTTP layer is exercised by the manual test plan, while the JSON contracts that the
 * model must satisfy are verified here against canned payloads.
 */
class OpenAiClientTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private OpenAiClient client() {
        return new OpenAiClient(TestProperties.withOpenAi(), mapper);
    }

    @Test
    void reportsEstimateProvenanceAndConfiguration() {
        OpenAiClient configured = client();

        assertThat(configured.isConfigured()).isTrue();
        assertThat(configured.missingProperties()).isEmpty();
        assertThat(configured.providerKey()).isEqualTo("openai");
        assertThat(configured.providerName()).isEqualTo("OpenAI");
        assertThat(configured.metricName()).isEqualTo("Estimated Domain Rank");
        assertThat(configured.source()).isEqualTo("openai-estimate");
        assertThat(configured.estimates()).isTrue();
    }

    @Test
    void missingKeyFailsWithProviderNotConfigured() {
        OpenAiClient unconfigured = new OpenAiClient(TestProperties.defaults(), mapper);

        assertThat(unconfigured.isConfigured()).isFalse();
        assertThat(unconfigured.missingProperties()).containsExactly("OPENAI_API_KEY");

        assertThatThrownBy(() -> unconfigured.organicSerp("seo tools", "example.com", "2840", "en",
                Device.DESKTOP, 100))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));

        assertThatThrownBy(() -> unconfigured.backlinkSummary("example.com"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));
    }

    @Test
    void parsesFoundRankEstimateAndUsesTargetDomainUrl() {
        ProviderData.SerpResult result = client().parseRankEstimate("""
                {"found":true,"position":12,"confidence":"low","title":"Example tools","snippet":"A snippet"}
                """, "example.com", 100);

        assertThat(result.depth()).isEqualTo(100);
        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).position()).isEqualTo(12);
        assertThat(result.items().get(0).url()).isEqualTo("https://example.com/");
        assertThat(result.items().get(0).title()).isEqualTo("Example tools");
    }

    @Test
    void neverProducesPositionZero() {
        ProviderData.SerpResult result = client().parseRankEstimate("""
                {"found":true,"position":0}
                """, "example.com", 100);

        assertThat(result.items()).isEmpty();
    }

    @Test
    void positionOutsideCheckedDepthBecomesNotFound() {
        ProviderData.SerpResult result = client().parseRankEstimate("""
                {"found":true,"position":101}
                """, "example.com", 100);

        assertThat(result.items()).isEmpty();
    }

    @Test
    void foundFalseProducesNoItemsEvenWhenAPositionIsPresent() {
        ProviderData.SerpResult result = client().parseRankEstimate("""
                {"found":false,"position":8}
                """, "example.com", 100);

        assertThat(result.items()).isEmpty();
    }

    @Test
    void markdownFencesAreStripped() {
        ProviderData.SerpResult result = client().parseRankEstimate("""
                ```json
                {"found":true,"position":3}
                ```
                """, "example.com", 100);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().get(0).position()).isEqualTo(3);
    }

    @Test
    void parsesDomainEstimateAndNeverInventsBacklinkCounts() {
        ProviderData.BacklinkSummary summary = client().parseDomainEstimate("""
                {"domainRank":63,"confidence":"low","rationale":"Well-known site."}
                """);

        assertThat(summary.domainRank()).isEqualTo(63);
        assertThat(summary.referringDomains()).isNull();
        assertThat(summary.backlinks()).isNull();
        assertThat(summary.referringPages()).isNull();
    }

    @Test
    void outOfRangeDomainRankIsTreatedAsUnavailable() {
        assertThat(client().parseDomainEstimate("{\"domainRank\":140}").domainRank()).isNull();
        assertThat(client().parseDomainEstimate("{\"domainRank\":-2}").domainRank()).isNull();
        assertThat(client().parseDomainEstimate("{}").domainRank()).isNull();
    }

    @Test
    void malformedJsonFailsWithProviderError() {
        assertThatThrownBy(() -> client().parseRankEstimate("not json", "example.com", 100))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_ERROR));
    }
}
