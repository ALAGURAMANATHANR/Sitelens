package com.seoanalytics.service;

import com.seoanalytics.config.AppProperties;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.KeywordTrackerRepository;
import com.seoanalytics.testsupport.TestProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KeywordCheckSchedulerTest {

    private final KeywordRankService keywordRankService = mock(KeywordRankService.class);
    private final KeywordTrackerRepository trackerRepository = mock(KeywordTrackerRepository.class);
    private final AppProperties properties =
            TestProperties.withScheduler(new AppProperties.Scheduler(true, 60_000, 2, 0));
    private final KeywordCheckScheduler scheduler =
            new KeywordCheckScheduler(keywordRankService, trackerRepository, properties);

    @Test
    void checksOnlyDueKeywordsAndHonorsBatchSize() {
        KeywordTrackerEntity dueFirst = tracker("k_due_1", Instant.now().minus(2, ChronoUnit.HOURS));
        KeywordTrackerEntity recent = tracker("k_recent", Instant.now().minus(10, ChronoUnit.SECONDS));
        KeywordTrackerEntity dueSecond = tracker("k_due_2", Instant.now().minus(1, ChronoUnit.HOURS));
        KeywordTrackerEntity dueThird = tracker("k_due_3", null);
        when(trackerRepository.findAllByOrderByLastCheckedAtAsc())
                .thenReturn(List.of(dueFirst, recent, dueSecond, dueThird));

        scheduler.runDueChecks();

        ArgumentCaptor<KeywordRankService.KeywordRankRequestValues> captured =
                ArgumentCaptor.forClass(KeywordRankService.KeywordRankRequestValues.class);
        verify(keywordRankService, times(2)).check(captured.capture());
        assertThat(captured.getAllValues())
                .extracting(KeywordRankService.KeywordRankRequestValues::keyword)
                .containsExactly("keyword-k_due_1", "keyword-k_due_2");
    }

    @Test
    void stopsAStalledTickWhenNoProviderIsConfigured() {
        KeywordTrackerEntity first = tracker("k_first", null);
        KeywordTrackerEntity second = tracker("k_second", null);
        when(trackerRepository.findAllByOrderByLastCheckedAtAsc()).thenReturn(List.of(first, second));
        when(keywordRankService.check(any())).thenThrow(ApiException.providerNotConfigured(
                "SerpApi is not configured.", Map.of("provider", "serpapi")));

        scheduler.runDueChecks();

        verify(keywordRankService, times(1)).check(any());
    }

    private static KeywordTrackerEntity tracker(String key, Instant lastCheckedAt) {
        return new KeywordTrackerEntity(UUID.randomUUID(), key, "keyword-" + key, "example.com", "2840",
                "United States", "en", "English", "Desktop", 100, Instant.now(), lastCheckedAt);
    }
}
