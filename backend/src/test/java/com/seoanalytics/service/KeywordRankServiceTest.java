package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.dto.KeywordRankResponse;
import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.KeywordRankingRepository;
import com.seoanalytics.repository.KeywordTrackerRepository;
import com.seoanalytics.testsupport.TestProperties;
import com.seoanalytics.util.Device;
import com.seoanalytics.util.KeywordKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KeywordRankServiceTest {

    private static final String KEYWORD = "seo tools";
    private static final String DOMAIN = "example.com";
    private static final String KEY = KeywordKeys.of(KEYWORD, DOMAIN, "2840", "en", "DESKTOP");

    private final SeoDataProvider provider = mock(SeoDataProvider.class);
    private final KeywordTrackerRepository trackerRepository = mock(KeywordTrackerRepository.class);
    private final KeywordRankingRepository rankingRepository = mock(KeywordRankingRepository.class);
    private final AppProperties properties = TestProperties.withDataForSeoCredentials();
    private final KeywordRankService service =
            new KeywordRankService(provider, trackerRepository, rankingRepository, properties);

    @BeforeEach
    void measuredProviderByDefault() {
        when(provider.organicSerpProvider()).thenReturn(provider);
        when(provider.providerKey()).thenReturn("dataforseo");
        when(provider.providerName()).thenReturn("DataForSEO");
        when(provider.metricName()).thenReturn("Domain Rank");
        when(provider.source()).thenReturn(ProviderData.SOURCE_MEASURED);
        when(provider.estimates()).thenReturn(false);
    }

    private KeywordTrackerEntity tracker() {
        return new KeywordTrackerEntity(java.util.UUID.randomUUID(), KEY, KEYWORD, DOMAIN, "2840", "United States",
                "en", "English", "DESKTOP", 100, Instant.now(), null);
    }

    private static KeywordRankService.KeywordRankRequestValues request() {
        return new KeywordRankService.KeywordRankRequestValues(KEYWORD, DOMAIN, "United States", "English", "Desktop");
    }

    private void stubTracker(KeywordTrackerEntity tracker) {
        when(trackerRepository.findByKeywordKey(KEY)).thenReturn(Optional.of(tracker));
        when(trackerRepository.save(any(KeywordTrackerEntity.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void stubSerp(List<ProviderData.SerpItem> items) {
        when(provider.isConfigured()).thenReturn(true);
        when(provider.organicSerp(eq(KEYWORD), eq(DOMAIN), eq("2840"), eq("en"), eq(Device.DESKTOP), anyInt()))
                .thenReturn(new ProviderData.ProviderValue<>(
                        new ProviderData.SerpResult(items, 100), false));
    }

    @Test
    void findsTargetDomainAndComputesImprovement() {
        KeywordTrackerEntity tracker = tracker();
        stubTracker(tracker);
        stubSerp(List.of(
                new ProviderData.SerpItem(1, "https://other.com/a", "Other", "a"),
                new ProviderData.SerpItem(7, "https://www.example.com/blog/seo-tools", "Example", "b")));

        KeywordRankingEntity previous = new KeywordRankingEntity(tracker,
                Instant.now().minus(1, ChronoUnit.DAYS), 9, true, 100, null, null, "url", "title", "snippet",
                "dataforseo");
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId()))
                .thenReturn(Optional.of(previous));
        when(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId()))
                .thenReturn(List.of(previous));
        when(rankingRepository.save(any(KeywordRankingEntity.class))).thenAnswer(i -> i.getArgument(0));

        KeywordRankResponse response = service.check(request());

        assertThat(response.found()).isTrue();
        assertThat(response.position()).isEqualTo(7);
        assertThat(response.positionLabel()).isEqualTo("7");
        assertThat(response.previousPosition()).isEqualTo(9);
        assertThat(response.change()).isEqualTo(2);
        assertThat(response.keywordKey()).isEqualTo(KEY);
        assertThat(response.location().code()).isEqualTo("2840");
        assertThat(response.device()).isEqualTo("DESKTOP");
        assertThat(response.result().url()).contains("example.com");
        assertThat(response.freshness()).isEqualTo("live");
        assertThat(response.provider()).isEqualTo("DataForSEO");
        assertThat(response.source()).isEqualTo(ProviderData.SOURCE_MEASURED);
    }

    @Test
    void missingResultUsesNullPositionAndNeverZero() {
        KeywordTrackerEntity tracker = tracker();
        stubTracker(tracker);
        stubSerp(List.of(new ProviderData.SerpItem(1, "https://other.com/a", "Other", "a")));
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId()))
                .thenReturn(Optional.empty());
        when(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId())).thenReturn(List.of());
        when(rankingRepository.save(any(KeywordRankingEntity.class))).thenAnswer(i -> i.getArgument(0));

        KeywordRankResponse response = service.check(request());

        assertThat(response.found()).isFalse();
        assertThat(response.position()).isNull();
        assertThat(response.change()).isNull();
        assertThat(response.positionLabel()).isEqualTo("Not found in the first 100 results checked.");
        assertThat(response.result()).isNull();

        ArgumentCaptor<KeywordRankingEntity> captor = ArgumentCaptor.forClass(KeywordRankingEntity.class);
        verify(rankingRepository).save(captor.capture());
        assertThat(captor.getValue().getPosition()).isNull();
        assertThat(captor.getValue().isFound()).isFalse();
    }

    @Test
    void repeatedRequestWithinDedupeWindowIsServedFromStorage() {
        KeywordTrackerEntity tracker = tracker();
        stubTracker(tracker);
        when(provider.isConfigured()).thenReturn(true);
        KeywordRankingEntity recent = new KeywordRankingEntity(tracker, Instant.now(), 5, true, 100, 8, 3,
                "https://example.com/x", "Title", "Snippet", "dataforseo");
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId()))
                .thenReturn(Optional.of(recent));
        when(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId())).thenReturn(List.of(recent));

        KeywordRankResponse response = service.check(request());

        assertThat(response.freshness()).isEqualTo("cached");
        assertThat(response.position()).isEqualTo(5);
        verify(provider, never()).organicSerp(anyString(), anyString(), anyString(), anyString(), any(), anyInt());
        verify(rankingRepository, never()).save(any(KeywordRankingEntity.class));
    }

    @Test
    void estimateIsLabelledAndDoesNotReuseRecentMeasuredObservation() {
        when(provider.providerKey()).thenReturn("openai");
        when(provider.providerName()).thenReturn("OpenAI");
        when(provider.metricName()).thenReturn("Estimated Domain Rank");
        when(provider.source()).thenReturn(ProviderData.SOURCE_ESTIMATE);
        when(provider.estimates()).thenReturn(true);
        when(provider.isConfigured()).thenReturn(true);

        KeywordTrackerEntity tracker = tracker();
        stubTracker(tracker);
        KeywordRankingEntity measured = new KeywordRankingEntity(tracker, Instant.now(), 5, true, 100, 8, 3,
                "https://example.com/x", "Title", "Snippet", "dataforseo");
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId()))
                .thenReturn(Optional.of(measured));
        when(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId())).thenReturn(List.of(measured));
        when(provider.organicSerp(eq(KEYWORD), eq(DOMAIN), eq("2840"), eq("en"), eq(Device.DESKTOP), anyInt()))
                .thenReturn(new ProviderData.ProviderValue<>(new ProviderData.SerpResult(List.of(
                        new ProviderData.SerpItem(12, "https://example.com/", "Estimated", "Estimated snippet")), 100),
                        false));
        when(rankingRepository.save(any(KeywordRankingEntity.class))).thenAnswer(i -> i.getArgument(0));

        KeywordRankResponse response = service.check(request());

        assertThat(response.provider()).isEqualTo("OpenAI");
        assertThat(response.source()).isEqualTo(ProviderData.SOURCE_ESTIMATE);
        assertThat(response.position()).isEqualTo(12);
        // A measured observation must not become the "previous" value of an estimate.
        assertThat(response.previousPosition()).isNull();
        assertThat(response.change()).isNull();
        verify(provider).organicSerp(KEYWORD, DOMAIN, "2840", "en", Device.DESKTOP, 100);

        ArgumentCaptor<KeywordRankingEntity> captor = ArgumentCaptor.forClass(KeywordRankingEntity.class);
        verify(rankingRepository).save(captor.capture());
        assertThat(captor.getValue().getProvider()).isEqualTo("openai");
    }

    @Test
    void missingCredentialsFailWithProviderNotConfigured() {
        when(provider.isConfigured()).thenReturn(false);
        when(provider.missingProperties()).thenReturn(List.of("DATAFORSEO_LOGIN", "DATAFORSEO_PASSWORD"));

        assertThatThrownBy(() -> service.check(request()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code())
                        .isEqualTo(ErrorCode.PROVIDER_NOT_CONFIGURED));
        verify(rankingRepository, never()).save(any());
    }

    @Test
    void unsupportedLocationIsRejected() {
        when(provider.isConfigured()).thenReturn(true);
        KeywordRankService.KeywordRankRequestValues bad =
                new KeywordRankService.KeywordRankRequestValues(KEYWORD, DOMAIN, "Atlantis", "English", "Desktop");
        assertThatThrownBy(() -> service.check(bad))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.INVALID_REQUEST));
    }

    @Test
    void unsupportedDeviceIsRejected() {
        when(provider.isConfigured()).thenReturn(true);
        KeywordRankService.KeywordRankRequestValues bad =
                new KeywordRankService.KeywordRankRequestValues(KEYWORD, DOMAIN, "United States", "English", "Tablet");
        assertThatThrownBy(() -> service.check(bad))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.INVALID_REQUEST));
    }

    @Test
    void historyThrowsNotFoundForUnknownKey() {
        when(trackerRepository.findByKeywordKey("k_unknown")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.history("k_unknown"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void historyReturnsNullablePositionsInOrderAndLabelsProvenance() {
        KeywordTrackerEntity tracker = tracker();
        when(trackerRepository.findByKeywordKey(KEY)).thenReturn(Optional.of(tracker));
        Instant now = Instant.now();
        when(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId())).thenReturn(List.of(
                new KeywordRankingEntity(tracker, now.minus(3, ChronoUnit.DAYS), 12, true, 100, null, null,
                        "u", "t", "s", "dataforseo"),
                new KeywordRankingEntity(tracker, now.minus(2, ChronoUnit.DAYS), 9, true, 100, 12, 3,
                        "u", "t", "s", "dataforseo"),
                new KeywordRankingEntity(tracker, now.minus(1, ChronoUnit.DAYS), null, false, 100, 9, null,
                        null, null, null, "openai")));

        var history = service.history(KEY);

        assertThat(history.keywordKey()).isEqualTo(KEY);
        assertThat(history.entries()).hasSize(3);
        assertThat(history.entries().get(0).position()).isEqualTo(12);
        assertThat(history.entries().get(0).provider()).isEqualTo("DataForSEO");
        assertThat(history.entries().get(0).source()).isEqualTo(ProviderData.SOURCE_MEASURED);
        assertThat(history.entries().get(2).position()).isNull();
        assertThat(history.entries().get(2).found()).isFalse();
        assertThat(history.entries().get(2).provider()).isEqualTo("OpenAI");
        assertThat(history.entries().get(2).source()).isEqualTo(ProviderData.SOURCE_ESTIMATE);
    }
}
