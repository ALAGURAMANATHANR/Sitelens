package com.seoanalytics.util;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Supported DataForSEO location and language codes. Requests may send either the code
 * or the human readable name; unsupported values are rejected instead of guessed.
 */
public final class Locations {

    public record Location(String code, String name) {
    }

    public record Language(String code, String name) {
    }

    private static final Map<String, String> LOCATIONS = new LinkedHashMap<>();
    private static final Map<String, String> LOCATION_ALIASES = new LinkedHashMap<>();
    private static final Map<String, String> LANGUAGES = new LinkedHashMap<>();

    static {
        LOCATIONS.put("2840", "United States");
        LOCATIONS.put("2826", "United Kingdom");
        LOCATIONS.put("2124", "Canada");
        LOCATIONS.put("2036", "Australia");
        LOCATIONS.put("2356", "India");
        LOCATIONS.put("2276", "Germany");
        LOCATIONS.put("2250", "France");
        LOCATIONS.put("2724", "Spain");
        LOCATIONS.put("2380", "Italy");
        LOCATIONS.put("2076", "Brazil");
        LOCATIONS.put("2528", "Netherlands");
        LOCATIONS.put("2392", "Japan");

        // ISO 3166-1 alpha-2 aliases used by public checker links (for example
        // Ahrefs-style ?country=us URLs). The canonical DataForSEO code remains the
        // stored identity; aliases only make the boundary easier to call.
        LOCATION_ALIASES.put("us", "2840");
        LOCATION_ALIASES.put("gb", "2826");
        LOCATION_ALIASES.put("uk", "2826");
        LOCATION_ALIASES.put("ca", "2124");
        LOCATION_ALIASES.put("au", "2036");
        LOCATION_ALIASES.put("in", "2356");
        LOCATION_ALIASES.put("de", "2276");
        LOCATION_ALIASES.put("fr", "2250");
        LOCATION_ALIASES.put("es", "2724");
        LOCATION_ALIASES.put("it", "2380");
        LOCATION_ALIASES.put("br", "2076");
        LOCATION_ALIASES.put("nl", "2528");
        LOCATION_ALIASES.put("jp", "2392");

        LANGUAGES.put("en", "English");
        LANGUAGES.put("es", "Spanish");
        LANGUAGES.put("fr", "French");
        LANGUAGES.put("de", "German");
        LANGUAGES.put("it", "Italian");
        LANGUAGES.put("pt", "Portuguese");
        LANGUAGES.put("ja", "Japanese");
        LANGUAGES.put("nl", "Dutch");
        LANGUAGES.put("hi", "Hindi");
    }

    private Locations() {
    }

    public static Optional<Location> resolveLocation(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String raw = input.trim();
        if (LOCATIONS.containsKey(raw)) {
            return Optional.of(new Location(raw, LOCATIONS.get(raw)));
        }
        String lower = raw.toLowerCase(Locale.ROOT);
        String aliasedCode = LOCATION_ALIASES.get(lower);
        if (aliasedCode != null) {
            return Optional.of(new Location(aliasedCode, LOCATIONS.get(aliasedCode)));
        }
        return LOCATIONS.entrySet().stream()
                .filter(e -> e.getValue().toLowerCase(Locale.ROOT).equals(lower))
                .findFirst()
                .map(e -> new Location(e.getKey(), e.getValue()));
    }

    public static Optional<Language> resolveLanguage(String input) {
        if (input == null || input.isBlank()) {
            return Optional.empty();
        }
        String raw = input.trim();
        String code = raw.toLowerCase(Locale.ROOT);
        if (LANGUAGES.containsKey(code)) {
            return Optional.of(new Language(code, LANGUAGES.get(code)));
        }
        return LANGUAGES.entrySet().stream()
                .filter(e -> e.getValue().toLowerCase(Locale.ROOT).equals(code))
                .findFirst()
                .map(e -> new Language(e.getKey(), e.getValue()));
    }

    public static List<Location> supportedLocations() {
        return LOCATIONS.entrySet().stream().map(e -> new Location(e.getKey(), e.getValue())).toList();
    }

    public static List<Language> supportedLanguages() {
        return LANGUAGES.entrySet().stream().map(e -> new Language(e.getKey(), e.getValue())).toList();
    }
}
