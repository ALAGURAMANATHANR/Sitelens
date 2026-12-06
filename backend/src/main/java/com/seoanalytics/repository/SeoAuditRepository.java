package com.seoanalytics.repository;

import com.seoanalytics.entity.SeoAuditEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SeoAuditRepository extends JpaRepository<SeoAuditEntity, UUID> {

    Page<SeoAuditEntity> findAllByOrderByCheckedAtDesc(Pageable pageable);

    Optional<SeoAuditEntity> findFirstByUrlIgnoreCaseOrderByCheckedAtDesc(String url);

    Optional<SeoAuditEntity> findFirstByFinalUrlIgnoreCaseOrderByCheckedAtDesc(String finalUrl);

    List<SeoAuditEntity> findTop8ByOrderByCheckedAtDesc();

    long count();

    @Query("select coalesce(avg(a.seoScore), 0) from SeoAuditEntity a")
    double averageSeoScore();

    @Query("select a.seoScore from SeoAuditEntity a order by a.checkedAt desc")
    List<Integer> findRecentScores(Pageable pageable);

    @Query("select a.seoScore from SeoAuditEntity a")
    List<Integer> findAllScores();
}
