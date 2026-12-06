package com.seoanalytics.client;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Stable SERP feature vocabulary shared by providers, storage and the API.
 *
 * <p>Provider payloads name the same surface differently (for example SerpApi's
 * {@code knowledge_graph} and DataForSEO's {@code knowledge_graph} item are both a
 * knowledge panel). Normalization happens here, once, so stored feature keys and API
 * labels do not depend on the provider that produced the observation.</p>
 */
public final class SerpFeatures {

    public static final String FEATURED_SNIPPET = "featured_snippet";
    public static final String KNOWLEDGE_PANEL = "knowledge_panel";
    public static final String LOCAL_PACK = "local_pack";
    public static final String PEOPLE_ALSO_ASK = "people_also_ask";
    public static final String IMAGE_PACK = "image_pack";
    public static final String VIDEO = "video";
    public static final String TOP_STORIES = "top_stories";
    public static final String SHOPPING = "shopping";
    public static final String SITELINKS = "sitelinks";
    public static final String AI_OVERVIEW = "ai_overview";
    public static final String ANSWER_BOX = "answer_box";
    public static final String RICH_SNIPPET = "rich_snippet";
    public static final String NEWS = "news";
    public static final String DISCUSSIONS = "discussions";
    public static final String RELATED_SEARCHES = "related_searches";

    private static final Map<String, String> LABELS = new LinkedHashMap<>();
    private static final Map<String, String> PROVIDER_ALIASES = new LinkedHashMap<>();

    static {
        LABELS.put(FEATURED_SNIPPET, "Featured snippet");
        LABELS.put(KNOWLEDGE_PANEL, "Knowledge panel");
        LABELS.put(LOCAL_PACK, "Local pack");
        LABELS.put(PEOPLE_ALSO_ASK, "People also ask");
        LABELS.put(IMAGE_PACK, "Image pack");
        LABELS.put(VIDEO, "Video");
        LABELS.put(TOP_STORIES, "Top stories");
        LABELS.put(SHOPPING, "Shopping");
        LABELS.put(SITELINKS, "Sitelinks");
        LABELS.put(AI_OVERVIEW, "AI overview");
        LABELS.put(ANSWER_BOX, "Answer box");
        LABELS.put(RICH_SNIPPET, "Rich snippet");
        LABELS.put(NEWS, "News");
        LABELS.put(DISCUSSIONS, "Discussions");
        LABELS.put(RELATED_SEARCHES, "Related searches");

        PROVIDER_ALIASES.put("featured_snippet", FEATURED_SNIPPET);
        PROVIDER_ALIASES.put("knowledge_graph", KNOWLEDGE_PANEL);
        PROVIDER_ALIASES.put("knowledge_panel", KNOWLEDGE_PANEL);
        PROVIDER_ALIASES.put("local_pack", LOCAL_PACK);
        PROVIDER_ALIASES.put("local_results", LOCAL_PACK);
        PROVIDER_ALIASES.put("local_services", LOCAL_PACK);
        PROVIDER_ALIASES.put("map", LOCAL_PACK);
        PROVIDER_ALIASES.put("people_also_ask", PEOPLE_ALSO_ASK);
        PROVIDER_ALIASES.put("related_questions", PEOPLE_ALSO_ASK);
        PROVIDER_ALIASES.put("images", IMAGE_PACK);
        PROVIDER_ALIASES.put("image_pack", IMAGE_PACK);
        PROVIDER_ALIASES.put("images_results", IMAGE_PACK);
        PROVIDER_ALIASES.put("inline_images", IMAGE_PACK);
        PROVIDER_ALIASES.put("video", VIDEO);
        PROVIDER_ALIASES.put("video_results", VIDEO);
        PROVIDER_ALIASES.put("top_stories", TOP_STORIES);
        PROVIDER_ALIASES.put("news", NEWS);
        PROVIDER_ALIASES.put("news_results", TOP_STORIES);
        PROVIDER_ALIASES.put("shopping", SHOPPING);
        PROVIDER_ALIASES.put("shopping_results", SHOPPING);
        PROVIDER_ALIASES.put("sitelinks", SITELINKS);
        PROVIDER_ALIASES.put("ai_overview", AI_OVERVIEW);
        PROVIDER_ALIASES.put("answer_box", ANSWER_BOX);
        PROVIDER_ALIASES.put("rich_snippet", RICH_SNIPPET);
        PROVIDER_ALIASES.put("discussions", DISCUSSIONS);
        PROVIDER_ALIASES.put("perspectives", DISCUSSIONS);
        PROVIDER_ALIASES.put("twitter", DISCUSSIONS);
        PROVIDER_ALIASES.put("related_searches", RELATED_SEARCHES);
    }

    private SerpFeatures() {
    }

    /** Human-readable label for a stable feature key. Unknown keys are humanized. */
    public static String label(String key) {
        if (key == null || key.isBlank()) {
            return "Unknown";
        }
        return LABELS.getOrDefault(key, key.replace('_', ' '));
    }

    /** Normalizes a provider surface name to the stable vocabulary, or null when ignored. */
    public static String normalize(String providerType) {
        if (providerType == null) {
            return null;
        }
        return PROVIDER_ALIASES.get(providerType.trim().toLowerCase());
    }

    /** Builds a de-duplicated, order-preserving feature list from provider values. */
    public static List<ProviderData.SerpFeature> features(Collection<String> providerTypes) {
        Set<String> keys = new LinkedHashSet<>();
        if (providerTypes != null) {
            for (String providerType : providerTypes) {
                String key = normalize(providerType);
                if (key != null) {
                    keys.add(key);
                }
            }
        }
        return keys.stream().map(ProviderData.SerpFeature::new).toList();
    }

    /** Parses the compact comma-separated representation stored in the database. */
    public static List<ProviderData.SerpFeature> parse(String stored) {
        if (stored == null || stored.isBlank()) {
            return List.of();
        }
        Set<String> keys = new LinkedHashSet<>();
        for (String part : stored.split(",")) {
            String key = part.trim();
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        return keys.stream().map(ProviderData.SerpFeature::new).toList();
    }

    /** Serializes features for storage. Unknown keys are preserved for forward compatibility. */
    public static String serialize(Collection<ProviderData.SerpFeature> features) {
        if (features == null || features.isEmpty()) {
            return null;
        }
        Set<String> keys = new LinkedHashSet<>();
        for (ProviderData.SerpFeature feature : features) {
            if (feature != null && feature.key() != null && !feature.key().isBlank()) {
                keys.add(feature.key());
            }
        }
        return keys.isEmpty() ? null : String.join(",", keys);
    }
}
