package com.seoanalytics.repository;

import com.seoanalytics.entity.KeywordRankingEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface KeywordRankingRepository extends JpaRepository<KeywordRankingEntity, Long> {

    Optional<KeywordRankingEntity> findFirstByTrackerIdOrderByCheckedAtDesc(UUID trackerId);

    List<KeywordRankingEntity> findByTrackerIdOrderByCheckedAtAsc(UUID trackerId);

    List<KeywordRankingEntity> findByTrackerIdAndCheckedAtBetweenOrderByCheckedAtAsc(
            UUID trackerId, Instant from, Instant to);

    List<KeywordRankingEntity> findByTrackerIdAndCheckedAtGreaterThanEqualOrderByCheckedAtAsc(
            UUID trackerId, Instant from);

    List<KeywordRankingEntity> findByTrackerIdAndCheckedAtLessThanEqualOrderByCheckedAtAsc(
            UUID trackerId, Instant to);

    List<KeywordRankingEntity> findByTrackerIdOrderByCheckedAtAsc(UUID trackerId, Pageable pageable);

    List<KeywordRankingEntity> findTop40ByOrderByCheckedAtDesc();

    @Query("select r from KeywordRankingEntity r where r.checkedAt >= :since order by r.checkedAt desc")
    List<KeywordRankingEntity> findRecentSince(@Param("since") Instant since, Pageable pageable);

    long count();
}
