package com.seoanalytics.service;

import com.seoanalytics.client.DataForSeoClient;
import com.seoanalytics.client.OpenAiClient;
import com.seoanalytics.client.PageSpeedClient;
import com.seoanalytics.client.SerpApiClient;
import com.seoanalytics.dto.ProviderStatusResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Provider status exposes per-operation selection and never routes SerpApi to domain data. */
class ProviderStatusServiceTest {

    private final OpenAiClient openAi = mock(OpenAiClient.class);
    private final DataForSeoClient dataForSeo = mock(DataForSeoClient.class);
    private final SerpApiClient serpApi = mock(SerpApiClient.class);
    private final PageSpeedClient pageSpeed = mock(PageSpeedClient.class);
    private final MockEnvironment environment = new MockEnvironment()
            .withProperty("spring.datasource.url", "jdbc:h2:mem:test");

    private final ProviderStatusService service = new ProviderStatusService(
            openAi, dataForSeo, serpApi, pageSpeed, environment);

    @BeforeEach
    void noProvidersAreConfigured() {
        when(openAi.isConfigured()).thenReturn(false);
        when(dataForSeo.isConfigured()).thenReturn(false);
        when(serpApi.isConfigured()).thenReturn(false);
        when(pageSpeed.isConfigured()).thenReturn(false);
    }

    @Test
    void serpApiIsActiveForRankButNotForDomainMetrics() {
        when(serpApi.isConfigured()).thenReturn(true);

        ProviderStatusResponse status = service.status();

        assertThat(status.activeProvider()).isEqualTo("serpapi");
        assertThat(status.activeDomainProvider()).isNull();
        assertThat(status.serpApi().configured()).isTrue();
        assertThat(status.serpApi().estimates()).isFalse();
        assertThat(status.providers()).hasSize(5);
        assertThat(status.providers()).extracting(ProviderStatusResponse.ProviderEntry::key)
                .containsExactly("openai", "dataforseo", "serpapi", "pagespeed", "database");
    }

    @Test
    void serpApiWinsRanksWhileOpenAiWinsDomainMetrics() {
        when(serpApi.isConfigured()).thenReturn(true);
        when(openAi.isConfigured()).thenReturn(true);
        when(dataForSeo.isConfigured()).thenReturn(true);

        ProviderStatusResponse status = service.status();

        assertThat(status.activeProvider()).isEqualTo("serpapi");
        assertThat(status.activeDomainProvider()).isEqualTo("openai");
        assertThat(status.openai().estimates()).isTrue();
    }

    @Test
    void openAiIsNeverActiveForKeywordRanks() {
        when(openAi.isConfigured()).thenReturn(true);

        ProviderStatusResponse status = service.status();

        assertThat(status.activeProvider()).isNull();
        assertThat(status.activeDomainProvider()).isEqualTo("openai");
    }

    @Test
    void dataForSeoIsTheFallbackForBothOperations() {
        when(dataForSeo.isConfigured()).thenReturn(true);

        ProviderStatusResponse status = service.status();

        assertThat(status.activeProvider()).isEqualTo("dataforseo");
        assertThat(status.activeDomainProvider()).isEqualTo("dataforseo");
        assertThat(status.dataForSeo().estimates()).isFalse();
    }

    @Test
    void missingProvidersProduceNullActiveKeysAndFiveEntries() {
        ProviderStatusResponse status = service.status();

        assertThat(status.activeProvider()).isNull();
        assertThat(status.activeDomainProvider()).isNull();
        assertThat(status.database().configured()).isTrue();
        assertThat(status.providers()).hasSize(5);
    }
}
