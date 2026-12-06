package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.dto.DomainRatingResponse;
import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.DomainMetricSnapshotRepository;
import com.seoanalytics.seo.PageFetcher;
import com.seoanalytics.testsupport.TestProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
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

class DomainRatingServiceTest {

    private final SeoDataProvider provider = mock(SeoDataProvider.class);
    private final DomainMetricSnapshotRepository repository = mock(DomainMetricSnapshotRepository.class);
    private final DomainRatingService service =
            new DomainRatingService(provider, repository, TestProperties.withDataForSeoCredentials(),
                    new SecurityReaIntegrationService(mock(PageFetcher.class), repository));

    @BeforeEach
    void measuredProviderByDefault() {
        when(provider.backlinkProvider()).thenReturn(provider);
        when(provider.providerKey()).thenReturn("dataforseo");
        when(provider.providerName()).thenReturn("DataForSEO");
        when(provider.metricName()).thenReturn("Domain Rank");
        when(provider.source()).thenReturn(ProviderData.SOURCE_MEASURED);
        when(provider.estimates()).thenReturn(false);
    }

    private DomainMetricSnapshotEntity snapshot(Instant recordedAt, Integer rank) {
        return new DomainMetricSnapshotEntity(UUID.randomUUID(), "example.com", "dataforseo", "Domain Rank",
                rank, 1200, 34000L, null, recordedAt, recordedAt);
    }

    @Test
    void returnsProviderAttributedMetrics() {
        when(provider.isConfigured()).thenReturn(true);
        when(repository.findFirstByDomainAndProviderOrderByRecordedAtDesc("example.com", "dataforseo"))
                .thenReturn(Optional.empty());
        when(provider.backlinkSummary("example.com")).thenReturn(new ProviderData.ProviderValue<>(
                new ProviderData.BacklinkSummary(42, 1204, 34021L, null), false));
        Instant old = Instant.now().minus(1, ChronoUnit.DAYS);
        when(repository.save(any(DomainMetricSnapshotEntity.class)))
                .thenAnswer(i -> i.getArgument(0));
        when(repository.findByDomainAndProviderOrderByRecordedAtAsc("example.com", "dataforseo"))
                .thenReturn(List.of(snapshot(old, 41)));

        DomainRatingResponse response = service.rate("https://www.example.com/some/path");

        assertThat(response.domain()).isEqualTo("example.com");
        assertThat(response.provider()).isEqualTo("DataForSEO");
        assertThat(response.providerKey()).isEqualTo("dataforseo");
        assertThat(response.source()).isEqualTo(ProviderData.SOURCE_MEASURED);
        assertThat(response.metricName()).isEqualTo("Domain Rank");
        assertThat(response.metrics().domainRank()).isEqualTo(42);
        assertThat(response.metrics().referringDomains()).isEqualTo(1204);
        assertThat(response.metrics().backlinks()).isEqualTo(34021L);
        assertThat(response.metrics().referringPages()).isNull();
        assertThat(response.freshness()).isEqualTo("live");
        assertThat(response.notes()).anyMatch(note -> note.contains("not Moz Domain Authority"));
        assertThat(response.history()).hasSize(1);
        assertThat(response.rea()).isNotNull();
        assertThat(response.rea().valuationStatus()).isEqualTo("available");
        assertThat(response.rea().valuation().confidence()).isEqualTo("high");
        assertThat(response.rea().locationStatus()).isEqualTo("unavailable");
    }

    @Test
    void recentSnapshotIsReusedInsteadOfCallingTheProviderAgain() {
        when(provider.isConfigured()).thenReturn(true);
        DomainMetricSnapshotEntity recent = snapshot(Instant.now().minus(1, ChronoUnit.HOURS), 40);
        when(repository.findFirstByDomainAndProviderOrderByRecordedAtDesc("example.com", "dataforseo"))
                .thenReturn(Optional.of(recent));
        when(repository.findByDomainAndProviderOrderByRecordedAtAsc("example.com", "dataforseo"))
                .thenReturn(List.of(recent));

        DomainRatingResponse response = service.rate("example.com");

        assertThat(response.freshness()).isEqualTo("cached");
        assertThat(response.metrics().domainRank()).isEqualTo(40);
        verify(provider, never()).backlinkSummary(anyString());
        verify(repository, never()).save(any());
    }

    @Test
    void openAiEstimateIsLabelledAndBacklinkCountsStayNull() {
        when(provider.providerKey()).thenReturn("openai");
        when(provider.providerName()).thenReturn("OpenAI");
        when(provider.metricName()).thenReturn("Estimated Domain Rank");
        when(provider.source()).thenReturn(ProviderData.SOURCE_ESTIMATE);
        when(provider.estimates()).thenReturn(true);
        when(provider.isConfigured()).thenReturn(true);
        when(repository.findFirstByDomainAndProviderOrderByRecordedAtDesc("example.com", "openai"))
                .thenReturn(Optional.empty());
        when(provider.backlinkSummary("example.com")).thenReturn(new ProviderData.ProviderValue<>(
                new ProviderData.BacklinkSummary(61, null, null, null), false));
        when(repository.save(any(DomainMetricSnapshotEntity.class))).thenAnswer(i -> i.getArgument(0));
        when(repository.findByDomainAndProviderOrderByRecordedAtAsc("example.com", "openai"))
                .thenReturn(List.of());

        DomainRatingResponse response = service.rate("example.com");

        assertThat(response.provider()).isEqualTo("OpenAI");
        assertThat(response.providerKey()).isEqualTo("openai");
        assertThat(response.source()).isEqualTo(ProviderData.SOURCE_ESTIMATE);
        assertThat(response.metricName()).isEqualTo("Estimated Domain Rank");
        assertThat(response.metrics().domainRank()).isEqualTo(61);
        assertThat(response.metrics().referringDomains()).isNull();
        assertThat(response.metrics().backlinks()).isNull();
        assertThat(response.metrics().referringPages()).isNull();
        assertThat(response.notes()).anyMatch(note -> note.contains("not a measured backlink index"));
        assertThat(response.notes()).anyMatch(note -> note.contains("cannot measure referring-domain"));
        assertThat(response.rea()).isNotNull();
        assertThat(response.rea().valuationStatus()).isEqualTo("available");
        assertThat(response.rea().valuation().confidence()).isEqualTo("low");
        assertThat(response.rea().valuation().drivers()).anyMatch(driver -> driver.key().equals("provenance")
                && driver.value().equals("openai-estimate"));

        var captor = org.mockito.ArgumentCaptor.forClass(DomainMetricSnapshotEntity.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getProvider()).isEqualTo("openai");
        assertThat(captor.getValue().getMetricName()).isEqualTo("Estimated Domain Rank");
        assertThat(captor.getValue().getReferringDomains()).isNull();
        assertThat(captor.getValue().getBacklinks()).isNull();
    }

    @Test
    void missingCredentialsFailWithProviderNotConfiguredAndNoFakeValues() {
        when(provider.isConfigured()).thenReturn(false);
        when(provider.missingProperties()).thenReturn(List.of("DATAFORSEO_LOGIN", "DATAFORSEO_PASSWORD"));

        assertThatThrownBy(() -> service.rate("example.com"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED);
                    assertThat(((ApiException) ex).details()).containsKey("missingProperties");
                });
        verify(repository, never()).save(any());
    }

    @Test
    void invalidDomainIsRejected() {
        assertThatThrownBy(() -> service.rate("not a domain"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.INVALID_REQUEST));
    }
}
