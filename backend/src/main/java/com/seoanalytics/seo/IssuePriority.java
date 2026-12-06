package com.seoanalytics.seo;

import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Semrush-style issue tiers used by the report UI and the health score.
 *
 * <p>{@code ERROR} issues are the only tier with a heavy score penalty, {@code WARNING}
 * issues use a medium penalty, and {@code NOTICE} issues are informational and never lower
 * the score. {@code PASSED} and {@code UNAVAILABLE} are not actionable issue tiers.</p>
 */
public enum IssuePriority {

    ERROR("error"),
    WARNING("warning"),
    NOTICE("notice"),
    PASSED("passed"),
    UNAVAILABLE("unavailable");

    private final String value;

    IssuePriority(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    /** Maps the internal check severity to the public issue tier. */
    public static IssuePriority fromSeverity(Severity severity) {
        return switch (severity) {
            case CRITICAL -> ERROR;
            case WARNING -> WARNING;
            case INFO -> NOTICE;
            case PASSED -> PASSED;
            case UNAVAILABLE -> UNAVAILABLE;
        };
    }

    public boolean isIssue() {
        return this == ERROR || this == WARNING || this == NOTICE;
    }
}
