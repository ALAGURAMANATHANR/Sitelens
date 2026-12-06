package com.seoanalytics.service;

import com.seoanalytics.client.DataForSeoClient;
import com.seoanalytics.client.OpenAiClient;
import com.seoanalytics.client.ProviderData;
import com.seoanalytics.entity.openseo.OpenSeoBacklinkMetricsEntity;
import com.seoanalytics.entity.openseo.OpenSeoDomainOverviewEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.openseo.OpenSeoBacklinkMetricsRepository;
import com.seoanalytics.repository.openseo.OpenSeoDomainOverviewRepository;
import com.seoanalytics.seo.UrlGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OpenSeoIntegrationServiceTest {
    private final OpenAiClient openAi = mock(OpenAiClient.class);
    private final DataForSeoClient dataForSeo = mock(DataForSeoClient.class);
    private final UrlGuard urlGuard = mock(UrlGuard.class);
    private final OpenSeoDomainOverviewRepository overviewRepository = mock(OpenSeoDomainOverviewRepository.class);
    private final OpenSeoBacklinkMetricsRepository backlinkRepository = mock(OpenSeoBacklinkMetricsRepository.class);
    private final OpenSeoIntegrationService service = new OpenSeoIntegrationService(openAi, dataForSeo, urlGuard,
            overviewRepository, backlinkRepository);

    @BeforeEach
    void allowPublicTestDomain() {
        when(urlGuard.validate("https://example.com")).thenReturn(URI.create("https://example.com"));
        when(overviewRepository.save(any(OpenSeoDomainOverviewEntity.class))).thenAnswer(call -> call.getArgument(0));
        when(backlinkRepository.save(any(OpenSeoBacklinkMetricsEntity.class))).thenAnswer(call -> call.getArgument(0));
    }

    @Test
    void fallsBackToDataForSeoWhenOpenAiFails() {
        when(openAi.isConfigured()).thenReturn(true);
        when(openAi.providerKey()).thenReturn("openai");
        when(openAi.backlinkSummary("example.com")).thenThrow(new ApiException(ErrorCode.PROVIDER_ERROR, "unavailable"));
        when(dataForSeo.isConfigured()).thenReturn(true);
        when(dataForSeo.providerKey()).thenReturn("dataforseo");
        when(dataForSeo.source()).thenReturn(ProviderData.SOURCE_MEASURED);
        when(dataForSeo.backlinkSummary("example.com")).thenReturn(new ProviderData.ProviderValue<>(
                new ProviderData.BacklinkSummary(47, 300, 2400L, 280), false));
        when(dataForSeo.domainOverview("example.com", "2840", "en")).thenReturn(
                new ProviderData.ProviderValue<>(new ProviderData.DomainOverview(1235L, 42L),
                        false, "dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED, false, java.util.List.of()));

        var response = service.analyzeDomain("https://www.example.com/path", null, null);

        assertThat(response.domain()).isEqualTo("example.com");
        assertThat(response.provider()).isEqualTo("dataforseo");
        assertThat(response.source()).isEqualTo(ProviderData.SOURCE_MEASURED);
        assertThat(response.status()).isEqualTo("LIVE");
        assertThat(response.authorityScore()).isEqualTo(47);
        assertThat(response.locationCode()).isEqualTo("2840");
        assertThat(response.languageCode()).isEqualTo("en");
        assertThat(response.organicTraffic()).isEqualTo(1235L);
        assertThat(response.organicKeywords()).isEqualTo(42L);
        assertThat(response.organicProvider()).isEqualTo("dataforseo");
        assertThat(response.organicSource()).isEqualTo(ProviderData.SOURCE_MEASURED);
        assertThat(response.organicStatus()).isEqualTo("LIVE");
        verify(urlGuard).validate("https://example.com");
        verify(overviewRepository).save(any(OpenSeoDomainOverviewEntity.class));
        verify(backlinkRepository).save(any(OpenSeoBacklinkMetricsEntity.class));
    }

    @Test
    void returnsAndPersistsUnavailableStateWhenNoProviderIsConfigured() {
        when(openAi.isConfigured()).thenReturn(false);
        when(dataForSeo.isConfigured()).thenReturn(false);

        var response = service.analyzeBacklinks("example.com");

        assertThat(response.status()).isEqualTo("UNAVAILABLE");
        assertThat(response.source()).isEqualTo("unavailable");
        assertThat(response.referringDomains()).isNull();
        assertThat(response.backlinks()).isNull();
        assertThat(response.notes()).contains("No domain-metrics provider is configured.");
        verify(backlinkRepository).save(any(OpenSeoBacklinkMetricsEntity.class));
        verify(openAi, never()).backlinkSummary(anyString());
        verify(dataForSeo, never()).backlinkSummary(anyString());
    }

    @Test
    void rejectsUnsafeHostBeforeCallingProvidersOrSaving() {
        when(urlGuard.validate("https://127.0.0.1")).thenThrow(new ApiException(ErrorCode.URL_NOT_ALLOWED, "blocked"));

        assertThatThrownBy(() -> service.analyzeDomain("127.0.0.1", null, null))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode())
                .isEqualTo(ErrorCode.URL_NOT_ALLOWED);

        verify(openAi, never()).isConfigured();
        verify(dataForSeo, never()).isConfigured();
        verify(overviewRepository, never()).save(any());
        verify(backlinkRepository, never()).save(any());
    }

    @Test
    void persistsMarketSpecificOrganicDomainMetrics() {
        when(dataForSeo.isConfigured()).thenReturn(true);
        when(dataForSeo.providerKey()).thenReturn("dataforseo");
        when(dataForSeo.source()).thenReturn(ProviderData.SOURCE_MEASURED);
        when(dataForSeo.backlinkSummary("example.com")).thenReturn(new ProviderData.ProviderValue<>(
                new ProviderData.BacklinkSummary(20, 10, 100L, 12), false));
        when(dataForSeo.domainOverview("example.com", "2826", "en")).thenReturn(
                new ProviderData.ProviderValue<>(new ProviderData.DomainOverview(900L, 18L),
                        true, "dataforseo", "DataForSEO", ProviderData.SOURCE_MEASURED, false, java.util.List.of()));

        var response = service.analyzeDomain("example.com", "United Kingdom", "English");

        assertThat(response.locationCode()).isEqualTo("2826");
        assertThat(response.languageCode()).isEqualTo("en");
        assertThat(response.organicTraffic()).isEqualTo(900L);
        assertThat(response.organicKeywords()).isEqualTo(18L);
        assertThat(response.organicStatus()).isEqualTo("CACHED");
        verify(dataForSeo).domainOverview("example.com", "2826", "en");
    }

    @Test
    void organicMetricsFailureDoesNotDiscardOtherDomainMetrics() {
        when(openAi.isConfigured()).thenReturn(true);
        when(openAi.providerKey()).thenReturn("openai");
        when(openAi.source()).thenReturn(ProviderData.SOURCE_ESTIMATE);
        when(openAi.backlinkSummary("example.com")).thenReturn(new ProviderData.ProviderValue<>(
                new ProviderData.BacklinkSummary(35, null, null, null), false));
        when(dataForSeo.isConfigured()).thenReturn(true);
        when(dataForSeo.domainOverview("example.com", "2840", "en"))
                .thenThrow(new ApiException(ErrorCode.PROVIDER_ERROR, "upstream details"));

        var response = service.analyzeDomain("example.com", null, null);

        assertThat(response.authorityScore()).isEqualTo(35);
        assertThat(response.organicTraffic()).isNull();
        assertThat(response.organicKeywords()).isNull();
        assertThat(response.organicStatus()).isEqualTo("UNAVAILABLE");
        assertThat(response.organicUnavailableReason())
                .isEqualTo("DataForSEO organic domain metrics are temporarily unavailable.");
    }

    @Test
    void rejectsUnsupportedMarketBeforeCallingProviders() {
        assertThatThrownBy(() -> service.analyzeDomain("example.com", "Atlantis", "en"))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).getCode())
                .isEqualTo(ErrorCode.INVALID_REQUEST);

        verify(openAi, never()).isConfigured();
        verify(dataForSeo, never()).isConfigured();
        verify(overviewRepository, never()).save(any());
    }

    @Test
    void readsLatestDomainOverviewForNormalizedMarket() {
        OpenSeoDomainOverviewEntity stored = new OpenSeoDomainOverviewEntity(
                UUID.randomUUID(), "example.com", "dataforseo", "dataforseo", "LIVE", 35,
                100, 800L, 70, null, "2826", "en", 1200L, 42L,
                "dataforseo", "dataforseo", "CACHED", null, Instant.now());
        when(overviewRepository.findFirstByDomainAndLocationCodeAndLanguageCodeOrderByFetchedAtDesc(
                "example.com", "2826", "en")).thenReturn(Optional.of(stored));

        var response = service.getDomainOverview("https://www.example.com/path", "uk", "English");

        assertThat(response.domain()).isEqualTo("example.com");
        assertThat(response.locationCode()).isEqualTo("2826");
        assertThat(response.languageCode()).isEqualTo("en");
        assertThat(response.organicTraffic()).isEqualTo(1200L);
        assertThat(response.organicKeywords()).isEqualTo(42L);
        assertThat(response.organicSource()).isEqualTo(ProviderData.SOURCE_MEASURED);
    }
}