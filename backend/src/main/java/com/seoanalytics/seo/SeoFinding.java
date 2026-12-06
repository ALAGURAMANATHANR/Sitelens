package com.seoanalytics.seo;

import java.util.List;

/**
 * A single audit check result.
 *
 * @param source   where the evidence comes from: {@code static-html}, {@code http} or {@code pagespeed}
 * @param requires what was needed to perform the check: {@code none}, {@code rendering} or {@code external-service}
 * @param weight   relative importance inside the category (1 = minor, 3 = major)
 * @param why      why the issue matters, shown in the issue detail drawer
 * @param affected exact URLs, selectors or element snippets affected by the finding
 */
public record SeoFinding(
        String id,
        String category,
        String label,
        Severity severity,
        String message,
        String recommendation,
        String actual,
        String expected,
        String source,
        String requires,
        int weight,
        String why,
        List<String> affected) {

    public static final String SOURCE_STATIC_HTML = "static-html";
    public static final String SOURCE_HTTP = "http";
    public static final String SOURCE_PAGESPEED = "pagespeed";

    public static final String REQUIRES_NONE = "none";
    public static final String REQUIRES_RENDERING = "rendering";
    public static final String REQUIRES_EXTERNAL = "external-service";

    /** Backwards-compatible constructor for callers that do not provide guidance/evidence yet. */
    public SeoFinding(String id, String category, String label, Severity severity, String message,
                      String recommendation, String actual, String expected, String source, String requires,
                      int weight) {
        this(id, category, label, severity, message, recommendation, actual, expected, source, requires,
                weight, null, List.of());
    }

    public SeoFinding {
        affected = affected == null ? List.of() : List.copyOf(affected);
    }

    public IssuePriority priority() {
        return IssuePriority.fromSeverity(severity);
    }

    public static SeoFinding passed(String id, SeoCategory category, String label, String message) {
        return new SeoFinding(id, category.key(), label, Severity.PASSED, message, null, null, null,
                SOURCE_STATIC_HTML, REQUIRES_NONE, 1);
    }

    public SeoFinding withWeight(int weight) {
        return new SeoFinding(id, category, label, severity, message, recommendation, actual, expected,
                source, requires, weight, why, affected);
    }

    public SeoFinding withSource(String newSource, String newRequires) {
        return new SeoFinding(id, category, label, severity, message, recommendation, actual, expected,
                newSource, newRequires, weight, why, affected);
    }
}
