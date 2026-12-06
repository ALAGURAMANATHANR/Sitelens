package com.seoanalytics.seo;

import java.util.Arrays;

/**
 * Audit categories and their relative weight in the overall 0-100 score. Weights sum to 100.
 */
public enum SeoCategory {
    TITLES("titles", "Titles & Headings", 16),
    METADATA("metadata", "Meta & Indexability", 16),
    CONTENT("content", "Content Structure", 10),
    IMAGES("images", "Images", 8),
    LINKS("links", "Links", 14),
    TECHNICAL("technical", "Technical & Crawlability", 16),
    SOCIAL("social", "Social Metadata", 8),
    STRUCTURED_DATA("structured-data", "Structured Data", 6),
    PERFORMANCE("performance", "Performance Signals", 6);

    private final String key;
    private final String label;
    private final int weight;

    SeoCategory(String key, String label, int weight) {
        this.key = key;
        this.label = label;
        this.weight = weight;
    }

    public String key() {
        return key;
    }

    public String label() {
        return label;
    }

    public int weight() {
        return weight;
    }

    public static SeoCategory fromKey(String key) {
        return Arrays.stream(values())
                .filter(c -> c.key.equals(key))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown category: " + key));
    }
}
