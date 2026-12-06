package com.seoanalytics.client;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.util.Device;
import com.seoanalytics.util.Locations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * SerpApi client for measured Google organic results.
 *
 * <p>SerpApi returns a real Google SERP for a keyword, market, language and device.
 * Only the {@code organic_results} array is used. The client sends the API key as the
 * {@code api_key} query parameter and never logs it. Responses are cached by request
 * identity and report {@code live}/{@code cached}.</p>
 *
 * <p>SerpApi does not provide a backlink/domain-authority index. Calling
 * {@link #backlinkSummary(String)} therefore fails with a descriptive 503 instead of
 * inventing domain metrics; DataForSEO or OpenAI must be used for those values.</p>
 */
@Component
public class SerpApiClient implements SeoDataProvider {

    public static final String PROVIDER_KEY = "serpapi";
    public static final String PROVIDER_NAME = "SerpApi";
    public static final String SOURCE_SERPAPI = ProviderData.SOURCE_SERPAPI;
    public static final String DOMAIN_METRIC_UNAVAILABLE = "Domain metrics not supported";

    private static final String DEFAULT_BASE_URL = "https://serpapi.com";
    private static final String SEARCH_PATH = "/search";
    private static final int MAX_RESULTS = 100;
    private static final Logger log = LoggerFactory.getLogger(SerpApiClient.class);

    private final AppProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final TtlCache<String, ProviderData.SerpResult> serpCache = new TtlCache<>(256);

    public SerpApiClient(AppProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        AppProperties.SerpApi config = config();
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(config.connectMs()))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    @Override
    public String providerKey() {
        return PROVIDER_KEY;
    }

    @Override
    public String providerName() {
        return PROVIDER_NAME;
    }

    /**
     * SerpApi is a SERP-only provider. This value is never used to store a domain
     * snapshot because the router never selects SerpApi for backlink lookups.
     */
    @Override
    public String metricName() {
        return DOMAIN_METRIC_UNAVAILABLE;
    }

    @Override
    public String source() {
        return SOURCE_SERPAPI;
    }

    @Override
    public boolean estimates() {
        return false;
    }

    @Override
    public boolean isConfigured() {
        return missingProperties().isEmpty();
    }

    @Override
    public List<String> missingProperties() {
        return isBlank(config().key()) ? List.of("SERP_API_KEY") : List.of();
    }

    /**
     * Fetches the live Google organic SERP. The target domain is not sent to SerpApi;
     * the caller filters the returned items for the target.
     */
    @Override
    public ProviderData.ProviderValue<ProviderData.SerpResult> organicSerp(
            String keyword, String targetDomain, String locationCode, String languageCode,
            Device device, int depth) {
        requireCredentials();
        int num = clampDepth(depth);
        String location = locationName(locationCode);
        String language = languageCode(languageCode);
        String country = countryCode(locationCode);
        String deviceValue = device == null ? "desktop" : device.providerValue();
        String cacheKey = String.join("|", SOURCE_SERPAPI,
                keyword.trim().toLowerCase(Locale.ROOT), location, language, country,
                deviceValue, Integer.toString(num));

        ProviderData.SerpResult cached = serpCache.get(cacheKey).orElse(null);
        if (cached != null) {
            return new ProviderData.ProviderValue<>(cached, true);
        }

        ProviderData.SerpResult parsed = parseOrganicResults(
                read(get(searchUri(keyword, locationCode, languageCode, device, num))), num);
        serpCache.put(cacheKey, parsed, Duration.ofSeconds(properties.cache().serpSeconds()).toMillis());
        return new ProviderData.ProviderValue<>(parsed, false);
    }

    /**
     * SerpApi cannot answer domain/backlink questions. Returning nulls here would make
     * the UI display a configured provider with no metrics, so the limitation is
     * reported explicitly instead.
     */
    @Override
    public ProviderData.ProviderValue<ProviderData.BacklinkSummary> backlinkSummary(String domain) {
        requireCredentials();
        throw ApiException.providerNotConfigured(
                "SerpApi does not provide backlink or domain-authority metrics.",
                Map.of(
                        "provider", PROVIDER_KEY,
                        "supportedOperations", List.of("organicSerp"),
                        "howToFix", "Configure DataForSEO or OpenAI for domain metrics. SerpApi is used for "
                                + "measured Google organic keyword positions only."));
    }

    /** Builds the SerpApi search URI with q/location/hl/gl/num and the API key. */
    URI searchUri(String keyword, String locationCode, String languageCode, Device device, int depth) {
        int num = clampDepth(depth);
        StringBuilder url = new StringBuilder(searchEndpoint()).append('?');
        appendQuery(url, "engine", "google");
        appendQuery(url, "q", keyword);
        appendQuery(url, "location", locationName(locationCode));
        appendQuery(url, "hl", languageCode(languageCode));
        appendQuery(url, "gl", countryCode(locationCode));
        appendQuery(url, "device", device == null ? "desktop" : device.providerValue());
        appendQuery(url, "num", Integer.toString(num));
        appendQuery(url, "api_key", config().key());
        return URI.create(url.toString());
    }

    /** Parses organic results and the SERP surfaces observed on the page. */
    ProviderData.SerpResult parseOrganicResults(JsonNode root, int depth) {
        if (root == null || !root.isObject()) {
            throw malformed("The SerpApi response was not a JSON object.");
        }
        String error = text(root, "error");
        if (error != null && !error.isBlank()) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "SerpApi returned an error: " + truncate(error));
        }

        List<String> surfaces = new ArrayList<>();
        root.fieldNames().forEachRemaining(surfaces::add);

        JsonNode results = root.get("organic_results");
        List<ProviderData.SerpItem> items = new ArrayList<>();
        if (results != null && results.isArray()) {
            for (JsonNode item : results) {
                if (item == null || !item.isObject()) {
                    continue;
                }
                Integer position = intOrNull(item, "position");
                if (position == null || position <= 0) {
                    continue;
                }
                String url = organicUrl(item);
                items.add(new ProviderData.SerpItem(position, url, textOrNull(item, "title"),
                        textOrNull(item, "snippet")));
                if (item.hasNonNull("sitelinks")) {
                    surfaces.add(SerpFeatures.SITELINKS);
                }
                if (item.hasNonNull("rich_snippet")) {
                    surfaces.add(SerpFeatures.RICH_SNIPPET);
                }
            }
        }
        return new ProviderData.SerpResult(List.copyOf(items), clampDepth(depth),
                SerpFeatures.features(surfaces));
    }

    /**
     * Resolves the best available result URL. SerpApi normally returns an absolute
     * {@code link}, but Google sometimes supplies a relative {@code /goto?url=...}
     * token instead. In that case {@code displayed_link} still identifies the result
     * host (and often its displayed path), so use it rather than discarding the match.
     */
    private static String organicUrl(JsonNode item) {
        String link = textOrNull(item, "link");
        if (isAbsoluteHttpUrl(link)) {
            return link;
        }
        String displayed = displayedUrl(textOrNull(item, "displayed_link"));
        if (displayed != null) {
            return displayed;
        }
        String url = textOrNull(item, "url");
        return isAbsoluteHttpUrl(url) ? url : null;
    }

    private static String displayedUrl(String displayed) {
        if (displayed == null || displayed.isBlank()) {
            return null;
        }
        String candidate = displayed.trim();
        int breadcrumb = candidate.indexOf('›');
        if (breadcrumb > 0) {
            candidate = candidate.substring(0, breadcrumb).trim();
        }
        if (candidate.isBlank()) {
            return null;
        }
        if (!candidate.startsWith("http://") && !candidate.startsWith("https://")) {
            candidate = "https://" + candidate;
        }
        return isAbsoluteHttpUrl(candidate) ? candidate : null;
    }

    private static boolean isAbsoluteHttpUrl(String value) {
        if (value == null || value.isBlank()) {
            return false;
        }
        try {
            URI uri = URI.create(value.trim());
            String scheme = uri.getScheme();
            return uri.getHost() != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /**
     * Maps HTTP failures to the documented API errors. A rejected key is treated as a
     * configuration problem (503); quota/rate limiting keeps the dedicated 429 code.
     */
    void throwIfHttpError(int status, String body) {
        String detail = errorMessage(body);
        String suffix = detail == null ? "" : " " + detail;
        if (status == 401 || status == 403) {
            throw ApiException.providerNotConfigured(
                    "SerpApi rejected the API key (HTTP " + status + ")." + suffix,
                    Map.of(
                            "provider", PROVIDER_KEY,
                            "missingProperties", List.of("SERP_API_KEY"),
                            "howToFix", "Check SERP_API_KEY on the backend and restart the service."));
        }
        if (status == 429) {
            throw new ClientException(ErrorCode.PROVIDER_QUOTA_EXCEEDED,
                    "SerpApi reported rate limiting or quota exhaustion (HTTP 429)." + suffix);
        }
        if (status >= 400) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "SerpApi returned HTTP " + status + "." + suffix);
        }
    }

    private JsonNode read(String body) {
        try {
            JsonNode root = body == null ? null : mapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw malformed("The SerpApi response was not a JSON object.");
            }
            return root;
        } catch (JsonProcessingException e) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "SerpApi returned a malformed JSON payload.", e);
        }
    }

    private String get(URI uri) {
        requireCredentials();
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofMillis(config().requestMs()))
                .header("Accept", "application/json")
                .header("User-Agent", "seo-analytics/1.0")
                .GET()
                .build();
        long start = System.nanoTime();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            long durationMs = (System.nanoTime() - start) / 1_000_000L;
            // Never log the URI: it contains the API key as a query parameter.
            log.info("provider-call provider={} host={} path={} status={} durationMs={}",
                    PROVIDER_NAME, uri.getHost(), uri.getPath(), response.statusCode(), durationMs);
            throwIfHttpError(response.statusCode(), response.body());
            return response.body();
        } catch (HttpTimeoutException e) {
            log.warn("provider-timeout provider={} path={}", PROVIDER_NAME, SEARCH_PATH);
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT,
                    "SerpApi did not respond within " + config().requestMs() + " ms.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT, "The SerpApi request was interrupted.");
        } catch (IOException e) {
            log.warn("provider-io-error provider={} path={} type={}", PROVIDER_NAME, SEARCH_PATH,
                    e.getClass().getSimpleName());
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "The SerpApi request failed (" + e.getClass().getSimpleName() + ").");
        }
    }

    private void requireCredentials() {
        List<String> missing = missingProperties();
        if (!missing.isEmpty()) {
            throw ApiException.providerNotConfigured(PROVIDER_NAME + " is not configured.", Map.of(
                    "missingProperties", missing,
                    "provider", PROVIDER_KEY,
                    "howToFix", "Set SERP_API_KEY on the backend and restart the service. SerpApi returns "
                            + "measured Google organic results for keyword-rank lookups."));
        }
    }

    private AppProperties.SerpApi config() {
        AppProperties.SerpApi config = properties.serpapi();
        if (config == null) {
            return new AppProperties.SerpApi("", DEFAULT_BASE_URL, 5000, 20000);
        }
        return config;
    }

    private String searchEndpoint() {
        String base = baseUrl();
        return base.endsWith(SEARCH_PATH) ? base : base + SEARCH_PATH;
    }

    private String baseUrl() {
        String configured = config().baseUrl();
        String base = isBlank(configured) ? DEFAULT_BASE_URL : configured.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        return base;
    }

    private static void appendQuery(StringBuilder url, String name, String value) {
        if (isBlank(value)) {
            return;
        }
        char last = url.charAt(url.length() - 1);
        url.append(last == '?' ? "" : "&").append(name).append('=')
                .append(URLEncoder.encode(value, StandardCharsets.UTF_8));
    }

    private static String locationName(String locationCode) {
        return Locations.resolveLocation(locationCode)
                .map(Locations.Location::name)
                .orElseGet(() -> isBlank(locationCode) ? "United States" : locationCode.trim());
    }

    private static String languageCode(String languageCode) {
        return Locations.resolveLanguage(languageCode)
                .map(Locations.Language::code)
                .orElseGet(() -> isBlank(languageCode) ? "en" : languageCode.trim().toLowerCase(Locale.ROOT));
    }

    /** Maps the supported DataForSEO location code to a SerpApi/Google country code. */
    private static String countryCode(String locationCode) {
        String code = Locations.resolveLocation(locationCode)
                .map(Locations.Location::code)
                .orElse(locationCode);
        if (isBlank(code)) {
            return "us";
        }
        return switch (code.trim()) {
            case "2840" -> "us";
            case "2826" -> "uk";
            case "2124" -> "ca";
            case "2036" -> "au";
            case "2356" -> "in";
            case "2276" -> "de";
            case "2250" -> "fr";
            case "2724" -> "es";
            case "2380" -> "it";
            case "2076" -> "br";
            case "2528" -> "nl";
            case "2392" -> "jp";
            default -> code.trim().matches("(?i)[a-z]{2}")
                    ? code.trim().toLowerCase(Locale.ROOT)
                    : "";
        };
    }

    private static int clampDepth(int depth) {
        return Math.max(1, Math.min(depth, MAX_RESULTS));
    }

    private String errorMessage(String body) {
        if (isBlank(body)) {
            return null;
        }
        try {
            JsonNode root = mapper.readTree(body);
            if (root != null && root.isObject()) {
                String error = text(root, "error");
                if (error != null && !error.isBlank()) {
                    return truncate(error);
                }
            }
        } catch (JsonProcessingException ignored) {
            // The status code is still enough to report a useful error.
        }
        return null;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) {
            return null;
        }
        return value.asText();
    }

    private static String textOrNull(JsonNode node, String field) {
        String value = text(node, field);
        return value == null || value.isBlank() ? null : value;
    }

    private static Integer intOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) {
            return null;
        }
        if (value.isNumber()) {
            return value.intValue();
        }
        try {
            return Integer.valueOf(value.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String truncate(String value) {
        return value.length() <= 200 ? value : value.substring(0, 200);
    }

    private static ClientException malformed(String message) {
        return new ClientException(ErrorCode.PROVIDER_ERROR, message);
    }
}
