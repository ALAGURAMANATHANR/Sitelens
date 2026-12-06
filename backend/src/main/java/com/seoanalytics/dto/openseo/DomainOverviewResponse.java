package com.seoanalytics.dto.openseo;

import java.time.Instant;
import java.util.List;

public record DomainOverviewResponse(
        String domain,
        Integer authorityScore,
        Integer referringDomains,
        Long backlinks,
        Integer referringPages,
        String provider,
        String source,
        String status,
        Instant fetchedAt,
        String unavailableReason,
        List<String> notes,
        String locationCode,
        String languageCode,
        Long organicTraffic,
        Long organicKeywords,
        String organicProvider,
        String organicSource,
        String organicStatus,
        String organicUnavailableReason) {
    public DomainOverviewResponse {
        notes = notes == null ? List.of() : List.copyOf(notes);
    }
}