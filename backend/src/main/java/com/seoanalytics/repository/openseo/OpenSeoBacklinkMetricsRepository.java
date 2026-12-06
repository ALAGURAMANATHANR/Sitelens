package com.seoanalytics.repository.openseo;

import com.seoanalytics.entity.openseo.OpenSeoBacklinkMetricsEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OpenSeoBacklinkMetricsRepository extends JpaRepository<OpenSeoBacklinkMetricsEntity, UUID> {
    Optional<OpenSeoBacklinkMetricsEntity> findFirstByDomainOrderByFetchedAtDesc(String domain);
}