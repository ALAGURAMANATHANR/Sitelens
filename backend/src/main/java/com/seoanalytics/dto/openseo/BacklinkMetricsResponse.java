package com.seoanalytics.dto.openseo;

import java.time.Instant;
import java.util.List;

public record BacklinkMetricsResponse(
        String domain,
        Integer referringDomains,
        Long backlinks,
        Integer referringPages,
        Long outboundDomains,
        Integer toxicityScore,
        String provider,
        String source,
        String status,
        Instant fetchedAt,
        List<String> notes) {
    public BacklinkMetricsResponse {
        notes = notes == null ? List.of() : List.copyOf(notes);
    }
}