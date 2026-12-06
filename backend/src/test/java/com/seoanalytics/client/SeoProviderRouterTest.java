package com.seoanalytics.client;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Per-operation provider precedence, including SerpApi's lack of domain metrics. */
class SeoProviderRouterTest {

    private final OpenAiClient openAi = mock(OpenAiClient.class);
    private final DataForSeoClient dataForSeo = mock(DataForSeoClient.class);
    private final SerpApiClient serpApi = mock(SerpApiClient.class);
    private final SeoProviderRouter router = new SeoProviderRouter(openAi, dataForSeo, serpApi);

    @BeforeEach
    void noProvidersAreConfigured() {
        when(openAi.isConfigured()).thenReturn(false);
        when(dataForSeo.isConfigured()).thenReturn(false);
        when(serpApi.isConfigured()).thenReturn(false);
    }

    @Test
    void organicSerpPrefersConfiguredSerpApi() {
        when(serpApi.isConfigured()).thenReturn(true);
        when(openAi.isConfigured()).thenReturn(true);
        when(dataForSeo.isConfigured()).thenReturn(true);

        assertThat(router.organicSerpProvider()).isSameAs(serpApi);
        assertThat(router.active()).isSameAs(serpApi);
    }

    @Test
    void organicSerpFallsBackToDataForSeoButNeverOpenAi() {
        when(openAi.isConfigured()).thenReturn(true);
        when(dataForSeo.isConfigured()).thenReturn(true);

        assertThat(router.organicSerpProvider()).isSameAs(dataForSeo);

        when(dataForSeo.isConfigured()).thenReturn(false);

        assertThat(router.organicSerpProvider()).isSameAs(serpApi);
    }

    @Test
    void domainProviderSkipsSerpApi() {
        when(serpApi.isConfigured()).thenReturn(true);
        when(openAi.isConfigured()).thenReturn(true);
        when(dataForSeo.isConfigured()).thenReturn(true);

        assertThat(router.backlinkProvider()).isSameAs(openAi);

        when(openAi.isConfigured()).thenReturn(false);

        assertThat(router.backlinkProvider()).isSameAs(dataForSeo);
    }

    @Test
    void reportsSerpApiForRanksAndOpenAiForDomainsWhenNothingIsConfigured() {
        assertThat(router.isConfigured()).isFalse();
        assertThat(router.organicSerpProvider()).isSameAs(serpApi);
        assertThat(router.backlinkProvider()).isSameAs(openAi);
    }

    @Test
    void isConfiguredWhenOnlySerpApiIsAvailable() {
        when(serpApi.isConfigured()).thenReturn(true);

        assertThat(router.isConfigured()).isTrue();
        assertThat(router.organicSerpProvider()).isSameAs(serpApi);
        assertThat(router.backlinkProvider()).isSameAs(openAi);
    }
}
