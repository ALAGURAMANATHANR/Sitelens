package com.seoanalytics.repository;

import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DomainMetricSnapshotRepository extends JpaRepository<DomainMetricSnapshotEntity, UUID> {

    Optional<DomainMetricSnapshotEntity> findFirstByDomainAndProviderOrderByRecordedAtDesc(String domain, String provider);

    Optional<DomainMetricSnapshotEntity> findFirstByDomainOrderByRecordedAtDesc(String domain);

    List<DomainMetricSnapshotEntity> findByDomainAndProviderOrderByRecordedAtAsc(String domain, String provider);

    List<DomainMetricSnapshotEntity> findTop10ByOrderByRecordedAtDesc();
}
