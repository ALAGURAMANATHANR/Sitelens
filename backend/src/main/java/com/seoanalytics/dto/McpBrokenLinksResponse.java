package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/** Broken-link evidence captured by an audit, with an explicit availability flag. */
public record McpBrokenLinksResponse(
        String auditId,
        String url,
        String finalUrl,
        Instant checkedAt,
        int brokenCount,
        boolean detailed,
        List<Item> items,
        String note) {

    public record Item(String url, Integer status, String reason) {
    }
}
