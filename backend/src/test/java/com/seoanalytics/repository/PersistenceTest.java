package com.seoanalytics.repository;

import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.entity.SeoAuditEntity;
import com.seoanalytics.entity.openseo.OpenSeoDomainOverviewEntity;
import com.seoanalytics.repository.openseo.OpenSeoDomainOverviewRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class PersistenceTest {

    @Autowired
    private SeoAuditRepository auditRepository;

    @Autowired
    private KeywordTrackerRepository trackerRepository;

    @Autowired
    private KeywordRankingRepository rankingRepository;

    @Autowired
    private OpenSeoDomainOverviewRepository domainOverviewRepository;

    @Test
    void auditsAreOrderedByMostRecentFirst() {
        Instant now = Instant.now();
        auditRepository.save(new SeoAuditEntity(UUID.randomUUID(), "https://older.example", "https://older.example",
                200, 60, 1, 2, 3, "Older", "{}", now.minusSeconds(3600)));
        auditRepository.save(new SeoAuditEntity(UUID.randomUUID(), "https://newer.example", "https://newer.example",
                200, 80, 0, 1, 4, "Newer", "{}", now));

        assertThat(auditRepository.findTop8ByOrderByCheckedAtDesc())
                .extracting(SeoAuditEntity::getUrl)
                .containsExactly("https://newer.example", "https://older.example");
        assertThat(auditRepository.averageSeoScore()).isEqualTo(70.0);
    }

    @Test
    void keywordKeyIsUnique() {
        trackerRepository.saveAndFlush(new KeywordTrackerEntity(UUID.randomUUID(), "k_key", "seo", "example.com",
                "2840", "United States", "en", "English", "DESKTOP", 100, Instant.now(), null));
        assertThatThrownBy(() -> trackerRepository.saveAndFlush(new KeywordTrackerEntity(UUID.randomUUID(), "k_key",
                "seo", "example.com", "2840", "United States", "en", "English", "DESKTOP", 100, Instant.now(), null)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateRankingForSameTrackerAndTimestampIsRejected() {
        KeywordTrackerEntity tracker = trackerRepository.saveAndFlush(new KeywordTrackerEntity(
                UUID.randomUUID(), "k_dup", "seo tools", "example.com", "2840", "United States", "en", "English",
                "DESKTOP", 100, Instant.now(), null));
        Instant checkedAt = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, checkedAt, 5, true, 100, null, null,
                "https://example.com", "Title", "Snippet", "dataforseo"));

        assertThatThrownBy(() -> rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, checkedAt, 6, true,
                100, null, null, "https://example.com", "Title", "Snippet", "dataforseo")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void missingPositionIsPersistedAsNull() {
        KeywordTrackerEntity tracker = trackerRepository.saveAndFlush(new KeywordTrackerEntity(
                UUID.randomUUID(), "k_null", "seo tools", "example.com", "2840", "United States", "en", "English",
                "DESKTOP", 100, Instant.now(), null));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, Instant.now(), null, false, 100, 7, null,
                null, null, null, "dataforseo"));

        Optional<KeywordRankingEntity> stored = rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId());
        assertThat(stored).isPresent();
        assertThat(stored.get().getPosition()).isNull();
        assertThat(stored.get().isFound()).isFalse();
        assertThat(stored.get().getPreviousPosition()).isEqualTo(7);
    }

    @Test
    void historyIsReturnedOldestFirst() {
        KeywordTrackerEntity tracker = trackerRepository.saveAndFlush(new KeywordTrackerEntity(
                UUID.randomUUID(), "k_hist", "seo tools", "example.com", "2840", "United States", "en", "English",
                "DESKTOP", 100, Instant.now(), null));
        Instant now = Instant.now();
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, now.minusSeconds(120), 10, true, 100, null,
                null, "u", "t", "s", "dataforseo"));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, now.minusSeconds(60), 8, true, 100, 10, 2,
                "u", "t", "s", "dataforseo"));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, now, null, false, 100, 8, null,
                null, null, null, "dataforseo"));

        assertThat(rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId()))
                .extracting(KeywordRankingEntity::getPosition)
                .containsExactly(10, 8, null);
    }

    @Test
    void serpFeaturesPersistPerObservation() {
        KeywordTrackerEntity tracker = trackerRepository.saveAndFlush(new KeywordTrackerEntity(
                UUID.randomUUID(), "k_features", "seo tools", "example.com", "2840", "United States", "en",
                "English", "DESKTOP", 100, Instant.now(), null));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, Instant.now(), 4, true, 100, null, null,
                "https://example.com", "Title", "Snippet", "serpapi",
                "featured_snippet,people_also_ask,ai_overview"));

        Optional<KeywordRankingEntity> stored =
                rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId());
        assertThat(stored).isPresent();
        assertThat(stored.get().getProvider()).isEqualTo("serpapi");
        assertThat(stored.get().getSerpFeatures())
                .isEqualTo("featured_snippet,people_also_ask,ai_overview");
    }

    @Test
    void organicDomainMetricsPersistPerMarket() {
        Instant fetchedAt = Instant.now();
        OpenSeoDomainOverviewEntity overview = new OpenSeoDomainOverviewEntity(
                UUID.randomUUID(), "example.com", "dataforseo", "dataforseo", "LIVE", 35,
                100, 800L, 70, null, "2826", "en", 1200L, 42L,
                "dataforseo", "dataforseo", "CACHED", null, fetchedAt);
        domainOverviewRepository.saveAndFlush(overview);

        OpenSeoDomainOverviewEntity stored = domainOverviewRepository
                .findFirstByDomainAndLocationCodeAndLanguageCodeOrderByFetchedAtDesc(
                        "example.com", "2826", "en")
                .orElseThrow();

        assertThat(stored.getOrganicTraffic()).isEqualTo(1200L);
        assertThat(stored.getOrganicKeywords()).isEqualTo(42L);
        assertThat(stored.getOrganicProvider()).isEqualTo("dataforseo");
        assertThat(stored.getOrganicStatus()).isEqualTo("CACHED");
    }

    @Test
    void historyRangeIsInclusive() {
        KeywordTrackerEntity tracker = trackerRepository.saveAndFlush(new KeywordTrackerEntity(
                UUID.randomUUID(), "k_range", "seo tools", "example.com", "2840", "United States", "en", "English",
                "DESKTOP", 100, Instant.now(), null));
        Instant start = Instant.parse("2026-10-01T00:00:00Z");
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, start.minusSeconds(1), 12, true, 100,
                null, null, "u", "t", "s", "dataforseo"));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, start, 10, true, 100, 12, 2,
                "u", "t", "s", "dataforseo"));
        rankingRepository.saveAndFlush(new KeywordRankingEntity(tracker, start.plusSeconds(3600), 8, true, 100,
                10, 2, "u", "t", "s", "dataforseo"));

        assertThat(rankingRepository.findByTrackerIdAndCheckedAtBetweenOrderByCheckedAtAsc(
                tracker.getId(), start, start.plusSeconds(3600)))
                .extracting(KeywordRankingEntity::getPosition)
                .containsExactly(10, 8);
    }
}
