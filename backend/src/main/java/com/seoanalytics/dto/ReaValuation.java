package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Indicative commercial value range for a domain, derived from provider authority
 * metrics. This is a transparent model estimate, not an appraisal, listing price or
 * liquidity claim.
 */
public record ReaValuation(
        String domain,
        String currency,
        long low,
        long mid,
        long high,
        String confidence,
        int confidenceScore,
        List<Driver> drivers,
        String methodology,
        Instant asOf,
        List<String> limitations) {

    public ReaValuation {
        drivers = drivers == null ? List.of() : List.copyOf(drivers);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }

    /** One observable input and how it was used by the valuation model. */
    public record Driver(String key, String label, String value, String detail) {
    }
}
