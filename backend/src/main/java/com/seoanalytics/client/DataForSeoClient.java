package com.seoanalytics.client;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * DataForSEO client (SERP, backlink summary, and organic domain overview). Credentials are read
 * from the backend environment only. Responses are parsed tolerantly and every failure is mapped
 * to a documented error code. Results are cached by request identity and report freshness.
 */
@Component
public class DataForSeoClient implements SeoDataProvider {

    public static final String PROVIDER_KEY = "dataforseo";
    public static final String PROVIDER_NAME = "DataForSEO";
    public static final String DOMAIN_RANK_METRIC = "Domain Rank";

    private static final String SERP_PATH = "/serp/google/organic/live/regular";
    private static final String BACKLINK_PATH = "/backlink_summary/live";
    private static final String DOMAIN_OVERVIEW_PATH = "/dataforseo_labs/google/domain_rank_overview/live";
    private static final long DOMAIN_OVERVIEW_TTL_MILLIS = Duration.ofHours(12).toMillis();
    private static final String HOST = "api.dataforseo.com";
    private static final Logger log = LoggerFactory.getLogger(DataForSeoClient.class);

    private final AppProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient http;
    private final TtlCache<String, ProviderData.SerpResult> serpCache = new TtlCache<>(256);
    private final TtlCache<String, ProviderData.BacklinkSummary> backlinkCache = new TtlCache<>(128);
    private final TtlCache<String, ProviderData.DomainOverview> domainOverviewCache = new TtlCache<>(128);

    public DataForSeoClient(AppProperties properties, ObjectMapper mapper) {
        this.properties = properties;
        this.mapper = mapper;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.dataforseo().connectMs()))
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

    @Override
    public String metricName() {
        return DOMAIN_RANK_METRIC;
    }

    @Override
    public String source() {
        return ProviderData.SOURCE_MEASURED;
    }

    @Override
    public boolean estimates() {
        return false;
    }

    /** True when both DataForSEO credentials are present. */
    @Override
    public boolean isConfigured() {
        return missingProperties().isEmpty();
    }

    /** The environment variable names that must be set to make this client usable. */
    @Override
    public List<String> missingProperties() {
        List<String> missing = new ArrayList<>();
        if (isBlank(properties.dataforseo().login())) {
            missing.add("DATAFORSEO_LOGIN");
        }
        if (isBlank(properties.dataforseo().password())) {
            missing.add("DATAFORSEO_PASSWORD");
        }
        return List.copyOf(missing);
    }

    /**
     * Runs a live organic SERP lookup and returns the raw (unfiltered) organic items.
     * The target domain is accepted for interface symmetry but DataForSEO returns the
     * full SERP, so it is not used to build the request.
     */
    @Override
    public ProviderData.ProviderValue<ProviderData.SerpResult> organicSerp(String keyword, String targetDomain,
                                                                          String locationCode, String languageCode,
                                                                          Device device, int depth) {
        requireCredentials();
        String cacheKey = String.join("|", "measured", keyword.trim().toLowerCase(Locale.ROOT),
                nullToEmpty(locationCode), nullToEmpty(languageCode),
                device == null ? "" : device.name(), Integer.toString(depth));
        ProviderData.SerpResult cached = serpCache.get(cacheKey).orElse(null);
        if (cached != null) {
            return new ProviderData.ProviderValue<>(cached, true);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("keyword", keyword);
        body.put("location_code", locationCodeOrText(locationCode));
        body.put("language_code", languageCode);
        body.put("depth", depth);
        body.put("device", device == null ? "desktop" : device.providerValue());
        ProviderData.SerpResult parsed = parseSerp(read(post(SERP_PATH, writeJson(body))), depth);
        serpCache.put(cacheKey, parsed, Duration.ofSeconds(properties.cache().serpSeconds()).toMillis());
        return new ProviderData.ProviderValue<>(parsed, false);
    }

    /** Fetches the backlink summary for a domain. */
    @Override
    public ProviderData.ProviderValue<ProviderData.BacklinkSummary> backlinkSummary(String domain) {
        requireCredentials();
        ProviderData.BacklinkSummary cached = backlinkCache.get(domain).orElse(null);
        if (cached != null) {
            return new ProviderData.ProviderValue<>(cached, true);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("target", domain);
        body.put("limit", 100);
        body.put("rank", 100);
        ProviderData.BacklinkSummary parsed = parseBacklinkSummary(read(post(BACKLINK_PATH, writeJson(body))));
        backlinkCache.put(domain, parsed, Duration.ofSeconds(properties.cache().backlinkSeconds()).toMillis());
        return new ProviderData.ProviderValue<>(parsed, false);
    }

    /** Fetches measured organic traffic and keyword-count metrics for a domain and market. */
    public ProviderData.ProviderValue<ProviderData.DomainOverview> domainOverview(
            String domain, String locationCode, String languageCode) {
        requireCredentials();
        String cacheKey = String.join("|", domain.trim().toLowerCase(Locale.ROOT),
                locationCode, languageCode);
        ProviderData.DomainOverview cached = domainOverviewCache.get(cacheKey).orElse(null);
        if (cached != null) {
            return new ProviderData.ProviderValue<>(cached, true, PROVIDER_KEY, PROVIDER_NAME,
                    ProviderData.SOURCE_MEASURED, false, List.of());
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("target", domain);
        body.put("location_code", locationCodeOrText(locationCode));
        body.put("language_code", languageCode);
        body.put("limit", 1);
        ProviderData.DomainOverview parsed =
                parseDomainOverview(read(post(DOMAIN_OVERVIEW_PATH, writeJson(body))));
        domainOverviewCache.put(cacheKey, parsed, DOMAIN_OVERVIEW_TTL_MILLIS);
        return new ProviderData.ProviderValue<>(parsed, false, PROVIDER_KEY, PROVIDER_NAME,
                ProviderData.SOURCE_MEASURED, false, List.of());
    }

    /** Parses an organic SERP envelope. The result is intentionally not filtered by domain. */
    ProviderData.SerpResult parseSerp(JsonNode root, int depth) {
        if (root == null || !root.isObject()) {
            throw malformed("The DataForSEO response was not a JSON object.");
        }
        checkEnvelopeStatus(intOrNull(root, "status_code"), text(root, "status_message"));
        JsonNode tasks = root.get("tasks");
        if (tasks == null || !tasks.isArray() || tasks.isEmpty()) {
            throw malformed("The DataForSEO response contained no tasks.");
        }
        List<ProviderData.SerpItem> items = new ArrayList<>();
        List<String> surfaces = new ArrayList<>();
        for (JsonNode task : tasks) {
            checkEnvelopeStatus(intOrNull(task, "status_code"), text(task, "status_message"));
            JsonNode results = task.get("result");
            if (results == null || !results.isArray()) {
                continue;
            }
            for (JsonNode result : results) {
                JsonNode resultItems = result.get("items");
                if (resultItems == null || !resultItems.isArray()) {
                    continue;
                }
                for (JsonNode item : resultItems) {
                    String type = text(item, "type");
                    surfaces.add(type);
                    if (!"organic".equalsIgnoreCase(type)) {
                        continue;
                    }
                    Integer position = intOrNull(item, "rank_absolute");
                    if (position == null) {
                        position = intOrNull(item, "rank_group");
                    }
                    if (position == null || position <= 0) {
                        continue;
                    }
                    items.add(new ProviderData.SerpItem(position, text(item, "url"), text(item, "title"),
                            text(item, "description")));
                    if (item.hasNonNull("sitelinks")) {
                        surfaces.add(SerpFeatures.SITELINKS);
                    }
                    if (item.hasNonNull("rich_snippet")) {
                        surfaces.add(SerpFeatures.RICH_SNIPPET);
                    }
                }
            }
        }
        return new ProviderData.SerpResult(List.copyOf(items), depth, SerpFeatures.features(surfaces));
    }

    /**
     * Parses a backlink summary tolerantly: a malformed or empty envelope yields an all-null
     * summary instead of an exception so callers can still report "no value returned".
     */
    ProviderData.BacklinkSummary parseBacklinkSummary(JsonNode root) {
        JsonNode node = null;
        if (root != null && root.isObject()) {
            JsonNode tasks = root.get("tasks");
            if (tasks != null && tasks.isArray()) {
                for (JsonNode task : tasks) {
                    JsonNode results = task.get("result");
                    if (results != null && results.isArray() && !results.isEmpty()) {
                        JsonNode result = results.get(0);
                        JsonNode summary = result.get("summary");
                        node = summary != null && summary.isObject() ? summary : result;
                        break;
                    }
                }
            }
        }
        if (node == null) {
            return new ProviderData.BacklinkSummary(null, null, null, null);
        }
        Integer rank = intOrNull(node, "rank");
        if (rank == null) {
            rank = intOrNull(node, "domain_rank");
        }
        return new ProviderData.BacklinkSummary(rank, intOrNull(node, "referring_domains"),
                longOrNull(node, "backlinks"), intOrNull(node, "referring_pages"));
    }

    /** Parses the first domain overview item; absent organic metrics remain null. */
    ProviderData.DomainOverview parseDomainOverview(JsonNode root) {
        if (root == null || !root.isObject()) {
            throw malformed("The DataForSEO response was not a JSON object.");
        }
        checkEnvelopeStatus(intOrNull(root, "status_code"), text(root, "status_message"));
        JsonNode tasks = root.get("tasks");
        if (tasks == null || !tasks.isArray()) {
            return new ProviderData.DomainOverview(null, null);
        }
        for (JsonNode task : tasks) {
            checkEnvelopeStatus(intOrNull(task, "status_code"), text(task, "status_message"));
            JsonNode results = task.get("result");
            if (results == null || !results.isArray()) {
                continue;
            }
            for (JsonNode result : results) {
                JsonNode items = result.get("items");
                if (items == null || !items.isArray() || items.isEmpty()) {
                    continue;
                }
                JsonNode organic = items.get(0).path("metrics").path("organic");
                if (organic.isMissingNode() || organic.isNull() || !organic.isObject()) {
                    continue;
                }
                return new ProviderData.DomainOverview(roundedLongOrNull(organic, "etv"),
                        roundedLongOrNull(organic, "count"));
            }
        }
        return new ProviderData.DomainOverview(null, null);
    }

    private JsonNode read(String body) {
        try {
            JsonNode root = body == null ? null : mapper.readTree(body);
            if (root == null || !root.isObject()) {
                throw malformed("The DataForSEO response was not a JSON object.");
            }
            return root;
        } catch (JsonProcessingException e) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "DataForSEO returned a malformed JSON payload.", e);
        }
    }

    private String post(String path, String jsonBody) {
        requireCredentials();
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.dataforseo().baseUrl() + path))
                .timeout(Duration.ofMillis(properties.dataforseo().requestMs()))
                .header("Content-Type", "application/json")
                .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                        (properties.dataforseo().login() + ":" + properties.dataforseo().password())
                                .getBytes(StandardCharsets.UTF_8)))
                .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                .build();
        long start = System.nanoTime();
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            long durationMs = (System.nanoTime() - start) / 1_000_000L;
            log.info("provider-call provider={} host={} path={} status={} durationMs={}",
                    PROVIDER_NAME, HOST, path, response.statusCode(), durationMs);
            int status = response.statusCode();
            if (status == 401 || status == 403) {
                throw new ClientException(ErrorCode.PROVIDER_ERROR,
                        "DataForSEO rejected the credentials (HTTP " + status + ").");
            }
            if (status == 402 || status == 429) {
                throw new ClientException(ErrorCode.PROVIDER_QUOTA_EXCEEDED,
                        "DataForSEO reported quota or credit exhaustion (HTTP " + status + ").");
            }
            if (status >= 400) {
                throw new ClientException(ErrorCode.PROVIDER_ERROR, "DataForSEO returned HTTP " + status + ".");
            }
            return response.body();
        } catch (HttpTimeoutException e) {
            log.warn("provider-timeout provider={} path={}", PROVIDER_NAME, path);
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT,
                    "DataForSEO did not respond within " + properties.dataforseo().requestMs() + " ms.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ClientException(ErrorCode.PROVIDER_TIMEOUT, "The DataForSEO request was interrupted.");
        } catch (IOException e) {
            log.warn("provider-io-error provider={} path={} type={}", PROVIDER_NAME, path,
                    e.getClass().getSimpleName());
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "The DataForSEO request failed (" + e.getClass().getSimpleName() + ").");
        }
    }

    private void requireCredentials() {
        List<String> missing = missingProperties();
        if (!missing.isEmpty()) {
            throw ApiException.providerNotConfigured(PROVIDER_NAME + " credentials are not configured.",
                    Map.of("missingProperties", missing, "provider", PROVIDER_KEY));
        }
    }

    private void checkEnvelopeStatus(Integer code, String message) {
        if (code == null || (code >= 20000 && code < 30000)) {
            return;
        }
        String detail = message == null || message.isBlank() ? "" : " " + truncate(message);
        int family = code / 100;
        if (family == 402 || family == 429) {
            throw new ClientException(ErrorCode.PROVIDER_QUOTA_EXCEEDED,
                    "DataForSEO reported quota or credit exhaustion (status " + code + ")." + detail);
        }
        if (family == 401 || family == 403) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "DataForSEO rejected the request as unauthorised (status " + code + ")." + detail);
        }
        throw new ClientException(ErrorCode.PROVIDER_ERROR,
                "DataForSEO returned an error (status " + code + ")." + detail);
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new ClientException(ErrorCode.PROVIDER_ERROR,
                    "The DataForSEO request body could not be serialized.", e);
        }
    }

    private static Object locationCodeOrText(String locationCode) {
        if (locationCode != null && locationCode.matches("\\d+")) {
            return Integer.valueOf(locationCode);
        }
        return locationCode;
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) {
            return null;
        }
        return value.asText();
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

    private static Long longOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) {
            return null;
        }
        if (value.isNumber()) {
            return value.longValue();
        }
        try {
            return Long.valueOf(value.asText().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long roundedLongOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.isContainerNode()) {
            return null;
        }
        try {
            return new BigDecimal(value.asText().trim())
                    .setScale(0, RoundingMode.HALF_UP)
                    .longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String truncate(String value) {
        return value.length() <= 200 ? value : value.substring(0, 200);
    }

    private static ClientException malformed(String message) {
        return new ClientException(ErrorCode.PROVIDER_ERROR, message);
    }
}
