package com.seoanalytics.util;

import com.seoanalytics.exception.ApiException;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;

/**
 * Search device types. The API accepts the display label ("Desktop"/"Mobile") and
 * translates it to the provider value.
 */
public enum Device {
    DESKTOP("Desktop", "desktop"),
    MOBILE("Mobile", "mobile");

    private final String label;
    private final String providerValue;

    Device(String label, String providerValue) {
        this.label = label;
        this.providerValue = providerValue;
    }

    public String label() {
        return label;
    }

    public String providerValue() {
        return providerValue;
    }

    public static Optional<Device> fromLabel(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String normalized = input.trim().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(d -> d.label.toLowerCase(Locale.ROOT).equals(normalized) || d.name().toLowerCase(Locale.ROOT).equals(normalized))
                .findFirst();
    }

    public static Device parseOrThrow(String input) {
        return fromLabel(input).orElseThrow(() -> ApiException.invalid(
                "Unsupported device '" + input + "'. Supported values: Desktop, Mobile."));
    }
}
