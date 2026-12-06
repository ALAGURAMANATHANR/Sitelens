package com.seoanalytics.dto;

import java.time.Instant;
import java.util.List;

/**
 * Static security posture from response headers and raw HTML. The engine mirrors
 * Semgrep-style rule evaluation; it does not invoke the Semgrep CLI or inspect source
 * repositories, dependencies, runtime JavaScript or server configuration.
 */
public record SecurityScanResponse(
        String requestedUrl,
        String finalUrl,
        Instant checkedAt,
        int score,
        String grade,
        Summary summary,
        Engine engine,
        List<HeaderCheck> headers,
        List<Finding> findings,
        List<String> limitations) {

    public SecurityScanResponse {
        headers = headers == null ? List.of() : List.copyOf(headers);
        findings = findings == null ? List.of() : List.copyOf(findings);
        limitations = limitations == null ? List.of() : List.copyOf(limitations);
    }

    public record Summary(int critical, int high, int medium, int low, int passed, int total) {
    }

    public record Engine(String name, String mode, int rulesEvaluated, String description) {
    }

    /**
     * One evaluated response-header rule. {@code status} is {@code present},
     * {@code missing}, {@code weak} or {@code not-applicable}.
     */
    public record HeaderCheck(String key, String label, String status, String value, String expected,
                              String severity, String owasp, String why, String recommendation,
                              String snippet) {
    }

    /** One confirmed static finding with a code-level remediation example. */
    public record Finding(String ruleId, String title, String severity, String owasp, String category,
                          String evidence, String recommendation, String snippet) {
    }
}
