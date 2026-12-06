package com.seoanalytics.seo;

import com.fasterxml.jackson.annotation.JsonValue;

/** Severity of an audit finding, exactly as documented in docs/API.md. */
public enum Severity {

    CRITICAL("critical"),
    WARNING("warning"),
    PASSED("passed"),
    INFO("info"),
    UNAVAILABLE("unavailable");

    private final String value;

    Severity(String value) {
        this.value = value;
    }

    @JsonValue
    public String value() {
        return value;
    }

    /** Alias used by the audit DTO mapping. */
    public String json() {
        return value;
    }
}
