package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.client.SerpFeatures;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.dto.KeywordHistoryResponse;
import com.seoanalytics.dto.KeywordListResponse;
import com.seoanalytics.dto.KeywordRankResponse;
import com.seoanalytics.dto.SerpFeatureDto;
import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.repository.KeywordRankingRepository;
import com.seoanalytics.repository.KeywordTrackerRepository;
import com.seoanalytics.util.Device;
import com.seoanalytics.util.Domains;
import com.seoanalytics.util.KeywordKeys;
import com.seoanalytics.util.Locations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Keyword rank checking.
 *
 * <p>History is attached to a deterministic {@code keywordKey} derived from
 * keyword + domain + location + language + device. A missing result is stored and returned
 * as {@code position = null} with {@code found = false} — never position 0.</p>
 *
 * <p>Every observation stores the provider key that produced it. The response exposes a
 * {@code source} label ({@code dataforseo} or {@code serpapi}) for the latest
 * observation and for every history point. De-duplication only reuses an observation
 * from the same provider. Historical rows recorded before OpenAI was removed from the
 * rank path may still carry {@code openai-estimate}; new checks never use that provider.</p>
 *
 * <p>The router selects the SERP-capable provider separately from the domain-metric
 * provider, because SerpApi can supply measured rankings but no backlink summary.</p>
 */
@Service
public class KeywordRankService {

    private static final Logger log = LoggerFactory.getLogger(KeywordRankService.class);
    private static final int RESPONSE_HISTORY_LIMIT = 30;
    private static final int CHECK_LOCK_STRIPES = 256;

    private final SeoDataProvider provider;
    private final KeywordTrackerRepository trackerRepository;
    private final KeywordRankingRepository rankingRepository;
    private final AppProperties properties;
    private final Object[] checkLocks = createCheckLocks();

    public KeywordRankService(SeoDataProvider provider, KeywordTrackerRepository trackerRepository,
                              KeywordRankingRepository rankingRepository, AppProperties properties) {
        this.provider = provider;
        this.trackerRepository = trackerRepository;
        this.rankingRepository = rankingRepository;
        this.properties = properties;
    }

    public KeywordRankResponse check(KeywordRankRequestValues values) {
        NormalizedKeyword normalized = normalize(values);
        synchronized (checkLock(normalized.keywordKey())) {
            return checkNormalized(normalized);
        }
    }

    /**
     * Serializes checks for the same keyword key inside this process. Without this, two
     * concurrent requests for a new tracker can both insert it (unique-key failure) or
     * both insert an observation at the same second. Multi-node deployments still need a
     * distributed lease or database upsert.
     */
    private KeywordRankResponse checkNormalized(NormalizedKeyword normalized) {
        String keyword = normalized.keyword();
        String domain = normalized.domain();
        Locations.Location location = normalized.location();
        Locations.Language language = normalized.language();
        Device device = normalized.device();
        String keywordKey = normalized.keywordKey();
        SeoDataProvider lookupProvider = provider.organicSerpProvider();

        if (!lookupProvider.isConfigured()) {
            throw ApiException.providerNotConfigured(lookupProvider.providerName() + " is not configured.", Map.of(
                    "provider", lookupProvider.providerKey(),
                    "missingProperties", lookupProvider.missingProperties(),
                    "keyword", keyword,
                    "howToFix", howToFix(lookupProvider)));
        }

        int depth = normalized.depth();
        KeywordTrackerEntity tracker = trackerRepository.findByKeywordKey(keywordKey)
                .orElseGet(() -> trackerRepository.save(new KeywordTrackerEntity(
                        UUID.randomUUID(), keywordKey, keyword, domain, location.code(), location.name(),
                        language.code(), language.name(), device.label(), depth, Instant.now(), null)));

        Optional<KeywordRankingEntity> last = rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId());
        Instant now = Instant.now();
        boolean lastFromSameProvider = last.map(ranking -> lookupProvider.providerKey().equals(ranking.getProvider()))
                .orElse(false);
        if (lastFromSameProvider && last.get().getCheckedAt()
                .isAfter(now.minus(properties.keyword().dedupeWindowMs(), ChronoUnit.MILLIS))) {
            log.info("Keyword ranking reused keywordKey={} provider={} checkedAt={}", keywordKey,
                    lookupProvider.providerKey(), last.get().getCheckedAt());
            return toResponse(tracker, last.get(), historyFor(tracker.getId()), true, false);
        }

        ProviderData.ProviderValue<ProviderData.SerpResult> serp = lookupProvider.organicSerp(
                keyword, domain, location.code(), language.code(), device, depth);
        String storedProvider = serp.providerKey() != null
                ? serp.providerKey()
                : lookupProvider.providerKey();
        Optional<ProviderData.SerpItem> match = findMatch(serp.value().items(), domain);

        // Only compare against the previous observation from the provider that actually
        // answered. Mixing two providers' SERP depths, or a legacy estimate with a
        // measurement, would create a silently misleading delta.
        List<KeywordRankingEntity> existingHistory =
                rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId());
        Integer previousPosition = existingHistory.stream()
                .filter(ranking -> storedProvider.equals(ranking.getProvider()))
                .reduce((first, second) -> second)
                .map(KeywordRankingEntity::getPosition)
                .orElse(null);
        Integer position = match.map(ProviderData.SerpItem::position).orElse(null);
        Integer change = (previousPosition != null && position != null) ? previousPosition - position : null;

        KeywordRankingEntity ranking = rankingRepository.save(new KeywordRankingEntity(
                tracker,
                now.truncatedTo(ChronoUnit.SECONDS),
                position,
                position != null,
                depth,
                previousPosition,
                change,
                match.map(ProviderData.SerpItem::url).orElse(null),
                match.map(ProviderData.SerpItem::title).orElse(null),
                match.map(ProviderData.SerpItem::snippet).orElse(null),
                storedProvider,
                SerpFeatures.serialize(serp.value().features())));
        tracker.setLastCheckedAt(ranking.getCheckedAt());
        tracker.setDepthChecked(depth);
        trackerRepository.save(tracker);

        log.info("Keyword ranking stored keywordKey={} position={} found={} provider={} fallback={} estimated={}",
                keywordKey, position, position != null, storedProvider, serp.fallback(),
                ProviderData.estimated(storedProvider));
        return toResponse(tracker, ranking, historyFor(tracker.getId()), serp.cached(), serp.fallback());
    }

    private Object checkLock(String keywordKey) {
        return checkLocks[Math.floorMod(keywordKey.hashCode(), checkLocks.length)];
    }

    private static Object[] createCheckLocks() {
        Object[] locks = new Object[CHECK_LOCK_STRIPES];
        for (int index = 0; index < locks.length; index++) {
            locks[index] = new Object();
        }
        return locks;
    }

    /**
     * Normalizes and validates the caller's tracking identity without touching a provider.
     * Async submitters use this to reject malformed locations/devices before enqueueing.
     */
    public NormalizedKeyword normalize(KeywordRankRequestValues values) {
        String keyword = values.keyword().trim();
        String domain = Domains.normalize(values.domain());
        Locations.Location location = Locations.resolveLocation(values.location())
                .orElseThrow(() -> ApiException.invalid("Unsupported location '" + values.location()
                        + "'. Supported locations: " + supportedLocationNames() + "."));
        Locations.Language language = Locations.resolveLanguage(values.language())
                .orElseThrow(() -> ApiException.invalid("Unsupported language '" + values.language()
                        + "'. Supported languages: " + supportedLanguageCodes() + "."));
        Device device = Device.parseOrThrow(values.device());
        String keywordKey = KeywordKeys.of(keyword, domain, location.code(), language.code(), device.name());
        return new NormalizedKeyword(keyword, domain, location, language, device, keywordKey,
                properties.keyword().defaultDepth());
    }

    public List<KeywordListResponse.Item> list() {
        return trackerRepository.findAllByOrderByLastCheckedAtDesc().stream()
                .map(tracker -> {
                    Optional<KeywordRankingEntity> last =
                            rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId());
                    return new KeywordListResponse.Item(
                            tracker.getKeywordKey(),
                            tracker.getKeyword(),
                            tracker.getTargetDomain(),
                            new KeywordListResponse.Ref(tracker.getLocationCode(), tracker.getLocationName()),
                            new KeywordListResponse.Ref(tracker.getLanguageCode(), tracker.getLanguageName()),
                            tracker.getDevice(),
                            tracker.getLastCheckedAt(),
                            last.map(KeywordRankingEntity::getPosition).orElse(null),
                            last.map(KeywordRankingEntity::getPreviousPosition).orElse(null),
                            last.map(KeywordRankingEntity::getChange).orElse(null),
                            last.map(KeywordRankingEntity::isFound).orElse(false),
                            last.map(ranking -> ProviderData.providerNameOf(ranking.getProvider())).orElse(null),
                            last.map(ranking -> ProviderData.sourceOf(ranking.getProvider()))
                                    .orElse(null),
                            tracker.getDepthChecked(),
                            last.map(ranking -> featureDtos(ranking.getSerpFeatures())).orElse(List.of()));
                })
                .toList();
    }

    public KeywordHistoryResponse history(String keywordKey) {
        return history(keywordKey, null, null);
    }

    public KeywordHistoryResponse history(String keywordKey, Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw ApiException.invalid("The history range is invalid: 'from' must be before or equal to 'to'.");
        }
        KeywordTrackerEntity tracker = trackerRepository.findByKeywordKey(keywordKey)
                .orElseThrow(() -> ApiException.notFound("No stored keyword identity exists with key '" + keywordKey + "'."));
        List<KeywordHistoryResponse.Entry> entries = rankingsFor(tracker.getId(), from, to).stream()
                .map(ranking -> new KeywordHistoryResponse.Entry(ranking.getCheckedAt(), ranking.getPosition(),
                        ranking.isFound(), ProviderData.providerNameOf(ranking.getProvider()),
                        ProviderData.sourceOf(ranking.getProvider()),
                        ranking.getDepthChecked(), featureDtos(ranking.getSerpFeatures())))
                .toList();
        return new KeywordHistoryResponse(
                tracker.getKeywordKey(),
                tracker.getKeyword(),
                tracker.getTargetDomain(),
                new KeywordHistoryResponse.Ref(tracker.getLocationCode(), tracker.getLocationName()),
                new KeywordHistoryResponse.Ref(tracker.getLanguageCode(), tracker.getLanguageName()),
                tracker.getDevice(),
                entries);
    }

    private List<KeywordRankingEntity> rankingsFor(UUID trackerId, Instant from, Instant to) {
        if (from != null && to != null) {
            return rankingRepository.findByTrackerIdAndCheckedAtBetweenOrderByCheckedAtAsc(trackerId, from, to);
        }
        if (from != null) {
            return rankingRepository.findByTrackerIdAndCheckedAtGreaterThanEqualOrderByCheckedAtAsc(trackerId, from);
        }
        if (to != null) {
            return rankingRepository.findByTrackerIdAndCheckedAtLessThanEqualOrderByCheckedAtAsc(trackerId, to);
        }
        return rankingRepository.findByTrackerIdOrderByCheckedAtAsc(trackerId);
    }

    private List<KeywordRankResponse.HistoryPoint> historyFor(UUID trackerId) {
        List<KeywordRankingEntity> all = rankingRepository.findByTrackerIdOrderByCheckedAtAsc(trackerId);
        int from = Math.max(0, all.size() - RESPONSE_HISTORY_LIMIT);
        return all.subList(from, all.size()).stream()
                .map(ranking -> new KeywordRankResponse.HistoryPoint(ranking.getCheckedAt(), ranking.getPosition(),
                        ranking.isFound(), ProviderData.sourceOf(ranking.getProvider())))
                .toList();
    }

    private static Optional<ProviderData.SerpItem> findMatch(List<ProviderData.SerpItem> items, String domain) {
        return items.stream()
                .filter(item -> Domains.tryHostOf(item.url())
                        .map(host -> Domains.hostMatches(host, domain))
                        .orElse(false))
                .findFirst();
    }

    private KeywordRankResponse toResponse(KeywordTrackerEntity tracker, KeywordRankingEntity ranking,
                                           List<KeywordRankResponse.HistoryPoint> history, boolean cached,
                                           boolean fallbackUsed) {
        String positionLabel = ranking.isFound() && ranking.getPosition() != null
                ? String.valueOf(ranking.getPosition())
                : "Not found in the first " + ranking.getDepthChecked() + " results checked.";
        KeywordRankResponse.Result result = ranking.getResultUrl() == null
                ? null
                : new KeywordRankResponse.Result(ranking.getResultUrl(), ranking.getResultTitle(),
                        ranking.getResultSnippet());
        String storedProvider = ranking.getProvider();
        return new KeywordRankResponse(
                tracker.getKeywordKey(),
                tracker.getKeyword(),
                tracker.getTargetDomain(),
                new KeywordRankResponse.Ref(tracker.getLocationCode(), tracker.getLocationName()),
                new KeywordRankResponse.Ref(tracker.getLanguageCode(), tracker.getLanguageName()),
                tracker.getDevice(),
                ranking.getCheckedAt(),
                ranking.isFound(),
                ranking.getPosition(),
                positionLabel,
                ranking.getPreviousPosition(),
                ranking.getChange(),
                ranking.getDepthChecked(),
                result,
                featureDtos(ranking.getSerpFeatures()),
                ProviderData.providerNameOf(storedProvider),
                ProviderData.sourceOf(storedProvider),
                fallbackUsed,
                cached ? "cached" : "live",
                history);
    }

    private static List<SerpFeatureDto> featureDtos(String storedFeatures) {
        return SerpFeatures.parse(storedFeatures).stream()
                .map(feature -> new SerpFeatureDto(feature.key(), SerpFeatures.label(feature.key())))
                .toList();
    }

    private String howToFix(SeoDataProvider lookupProvider) {
        List<String> missing = lookupProvider.missingProperties();
        if (missing.isEmpty()) {
            return "Configure a data provider on the backend and restart the service.";
        }
        String capability = switch (lookupProvider.providerKey()) {
            case "serpapi" -> "SerpApi returns measured Google organic results.";
            default -> "DataForSEO returns measured SERP data.";
        };
        return "Set " + String.join(" and ", missing) + " on the backend and restart the service. "
                + capability;
    }

    private static String supportedLocationNames() {
        return Locations.supportedLocations().stream()
                .map(Locations.Location::name)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
    }

    private static String supportedLanguageCodes() {
        return Locations.supportedLanguages().stream()
                .map(Locations.Language::code)
                .reduce((a, b) -> a + ", " + b)
                .orElse("");
    }

    /** Normalized input for a rank check. */
    public record KeywordRankRequestValues(String keyword, String domain, String location, String language,
                                           String device) {
    }

    /** Validated tracking identity used by synchronous and asynchronous checks. */
    public record NormalizedKeyword(String keyword, String domain, Locations.Location location,
                                    Locations.Language language, Device device, String keywordKey, int depth) {
    }
}
