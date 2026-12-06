package com.seoanalytics.service;

import com.seoanalytics.dto.SerpOverviewResponse;
import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.repository.KeywordRankingRepository;
import com.seoanalytics.repository.KeywordTrackerRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SerpOverviewServiceTest {

    private final KeywordTrackerRepository trackerRepository = mock(KeywordTrackerRepository.class);
    private final KeywordRankingRepository rankingRepository = mock(KeywordRankingRepository.class);
    private final SerpOverviewService service = new SerpOverviewService(trackerRepository, rankingRepository);

    @Test
    void distinguishesUncheckedFromNotFound() {
        KeywordTrackerEntity unchecked = tracker("k_unchecked");
        KeywordTrackerEntity notFound = tracker("k_not_found");
        KeywordRankingEntity absent = new KeywordRankingEntity(notFound, Instant.now(), null, false, 100,
                null, null, null, null, null, "dataforseo", "people_also_ask");
        when(trackerRepository.findAllByOrderByLastCheckedAtDesc())
                .thenReturn(List.of(unchecked, notFound));
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(unchecked.getId()))
                .thenReturn(Optional.empty());
        when(rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(notFound.getId()))
                .thenReturn(Optional.of(absent));

        SerpOverviewResponse response = service.overview(null, null);

        assertThat(response.trackedKeywords()).isEqualTo(2);
        assertThat(response.found()).isZero();
        assertThat(response.notFound()).isEqualTo(1);
        assertThat(response.unchecked()).isEqualTo(1);
        assertThat(response.featureBreakdown()).hasSize(1);
        assertThat(response.featureBreakdown().get(0).key()).isEqualTo("people_also_ask");
        assertThat(response.items()).extracting(SerpOverviewResponse.Item::checkedAt)
                .containsExactly(null, absent.getCheckedAt());
        assertThat(response.items()).extracting(SerpOverviewResponse.Item::source)
                .containsExactly(null, "dataforseo");
    }

    private static KeywordTrackerEntity tracker(String key) {
        return new KeywordTrackerEntity(UUID.randomUUID(), key, "keyword-" + key, "example.com", "2840",
                "United States", "en", "English", "Desktop", 100, Instant.now(), null);
    }
}
