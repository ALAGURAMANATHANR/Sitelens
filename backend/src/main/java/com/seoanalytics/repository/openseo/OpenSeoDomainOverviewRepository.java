package com.seoanalytics.repository.openseo;

import com.seoanalytics.entity.openseo.OpenSeoDomainOverviewEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface OpenSeoDomainOverviewRepository extends JpaRepository<OpenSeoDomainOverviewEntity, UUID> {
    Optional<OpenSeoDomainOverviewEntity> findFirstByDomainAndLocationCodeAndLanguageCodeOrderByFetchedAtDesc(
            String domain, String locationCode, String languageCode);
}