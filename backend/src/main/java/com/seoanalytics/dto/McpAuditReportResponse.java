package com.seoanalytics.dto;

/** Full stored audit report plus the tool identity, suitable for an agent tool result. */
public record McpAuditReportResponse(
        String tool,
        String auditId,
        AuditResponse report) {
}
