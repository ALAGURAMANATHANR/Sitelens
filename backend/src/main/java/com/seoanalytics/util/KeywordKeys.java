package com.seoanalytics.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Stable keyword-tracking identity.
 *
 * <p>{@code keywordKey = "k_" + first 16 hex chars of SHA-256 over
 * lower(keyword)|lower(domain)|locationCode|languageCode|device}.
 */
public final class KeywordKeys {

    private static final String PREFIX = "k_";

    private KeywordKeys() {
    }

    public static String of(String keyword, String domain, String locationCode, String languageCode, String device) {
        String material = normalize(keyword) + "|"
                + normalize(domain) + "|"
                + normalize(locationCode) + "|"
                + normalize(languageCode) + "|"
                + normalize(device);
        byte[] digest = sha256(material);
        String hex = HexFormat.of().formatHex(digest);
        return PREFIX + hex.substring(0, 16);
    }

    private static String normalize(String value) {
        return nullToEmpty(value).trim().toLowerCase(Locale.ROOT);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static byte[] sha256(String material) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
