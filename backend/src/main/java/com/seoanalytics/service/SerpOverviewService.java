package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SerpFeatures;
import com.seoanalytics.dto.SerpFeatureDto;
import com.seoanalytics.dto.SerpOverviewResponse;
import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.repository.KeywordRankingRepository;
import com.seoanalytics.repository.KeywordTrackerRepository;
import com.seoanalytics.util.Domains;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Current SERP snapshot for the stored keyword-identity set. Values come from persisted
 * observations only; no provider is called while rendering the dashboard.
 */
@Service
public class SerpOverviewService {

    private final KeywordTrackerRepository trackerRepository;
    private final KeywordRankingRepository rankingRepository;

    public SerpOverviewService(KeywordTrackerRepository trackerRepository,
                               KeywordRankingRepository rankingRepository) {
        this.trackerRepository = trackerRepository;
        this.rankingRepository = rankingRepository;
    }

    public SerpOverviewResponse overview(String keywordKey, String domain) {
        List<KeywordTrackerEntity> trackers = trackers(keywordKey, domain);
        List<SerpOverviewResponse.Item> items = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        int found = 0;
        int notFound = 0;
        int unchecked = 0;
        int improved = 0;
        int declined = 0;
        int unchanged = 0;
        long positionTotal = 0;
        int positionCount = 0;

        for (KeywordTrackerEntity tracker : trackers) {
            Optional<KeywordRankingEntity> latest =
                    rankingRepository.findFirstByTrackerIdOrderByCheckedAtDesc(tracker.getId());
            KeywordRankingEntity ranking = latest.orElse(null);
            List<SerpFeatureDto> features = ranking == null
                    ? List.of()
                    : featureDtos(ranking.getSerpFeatures());
            features.forEach(feature -> counts.merge(feature.key(), 1, Integer::sum));

            boolean isFound = ranking != null && ranking.isFound() && ranking.getPosition() != null;
            if (isFound) {
                found++;
            } else if (ranking == null) {
                unchecked++;
            } else {
                notFound++;
            }
            Integer change = ranking == null ? null : ranking.getChange();
            if (change != null && change > 0) {
                improved++;
            } else if (change != null && change < 0) {
                declined++;
            } else if (change != null) {
                unchanged++;
            }
            if (isFound && ranking.getPosition() != null) {
                positionTotal += ranking.getPosition();
                positionCount++;
            }

            items.add(new SerpOverviewResponse.Item(
                    tracker.getKeywordKey(),
                    tracker.getKeyword(),
                    tracker.getTargetDomain(),
                    new SerpOverviewResponse.Ref(tracker.getLocationCode(), tracker.getLocationName()),
                    new SerpOverviewResponse.Ref(tracker.getLanguageCode(), tracker.getLanguageName()),
                    tracker.getDevice(),
                    ranking == null ? null : ranking.getCheckedAt(),
                    isFound,
                    ranking == null ? null : ranking.getPosition(),
                    ranking == null ? null : ranking.getPreviousPosition(),
                    change,
                    ranking == null ? null : ProviderData.providerNameOf(ranking.getProvider()),
                    ranking == null ? null : ProviderData.sourceOf(ranking.getProvider()),
                    features));
        }

        List<SerpOverviewResponse.FeatureCount> featureBreakdown = counts.entrySet().stream()
                .map(entry -> new SerpOverviewResponse.FeatureCount(
                        entry.getKey(), SerpFeatures.label(entry.getKey()), entry.getValue()))
                .sorted(Comparator.comparingInt(SerpOverviewResponse.FeatureCount::count).reversed()
                        .thenComparing(SerpOverviewResponse.FeatureCount::label))
                .toList();
        Double averagePosition = positionCount == 0 ? null : (double) positionTotal / positionCount;

        return new SerpOverviewResponse(
                Instant.now(),
                trackers.size(),
                found,
                notFound,
                unchecked,
                improved,
                declined,
                unchanged,
                averagePosition,
                featureBreakdown,
                items);
    }

    private List<KeywordTrackerEntity> trackers(String keywordKey, String domain) {
        List<KeywordTrackerEntity> trackers;
        if (keywordKey != null && !keywordKey.isBlank()) {
            KeywordTrackerEntity tracker = trackerRepository.findByKeywordKey(keywordKey)
                    .orElseThrow(() -> ApiException.notFound(
                            "No stored keyword identity exists with key '" + keywordKey + "'."));
            trackers = List.of(tracker);
        } else {
            trackers = trackerRepository.findAllByOrderByLastCheckedAtDesc();
        }
        if (domain == null || domain.isBlank()) {
            return trackers;
        }
        String normalized = Domains.normalize(domain);
        return trackers.stream()
                .filter(tracker -> normalized.equalsIgnoreCase(tracker.getTargetDomain()))
                .toList();
    }

    private static List<SerpFeatureDto> featureDtos(String storedFeatures) {
        return SerpFeatures.parse(storedFeatures).stream()
                .map(feature -> new SerpFeatureDto(feature.key(), SerpFeatures.label(feature.key())))
                .toList();
    }
}
