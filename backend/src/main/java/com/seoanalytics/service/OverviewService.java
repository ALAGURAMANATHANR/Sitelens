package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.dto.OverviewResponse;
import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import com.seoanalytics.entity.KeywordRankingEntity;
import com.seoanalytics.entity.KeywordTrackerEntity;
import com.seoanalytics.entity.SeoAuditEntity;
import com.seoanalytics.repository.DomainMetricSnapshotRepository;
import com.seoanalytics.repository.KeywordRankingRepository;
import com.seoanalytics.repository.KeywordTrackerRepository;
import com.seoanalytics.repository.SeoAuditRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Aggregates the dashboard from persisted data only. Never fabricates values: an empty
 * database produces zero counts and empty collections.
 */
@Service
public class OverviewService {

    private static final int ACTIVITY_LIMIT = 10;

    private final SeoAuditRepository auditRepository;
    private final KeywordTrackerRepository trackerRepository;
    private final KeywordRankingRepository rankingRepository;
    private final DomainMetricSnapshotRepository snapshotRepository;
    private final SeoDataProvider provider;

    public OverviewService(SeoAuditRepository auditRepository, KeywordTrackerRepository trackerRepository,
                           KeywordRankingRepository rankingRepository,
                           DomainMetricSnapshotRepository snapshotRepository, SeoDataProvider provider) {
        this.auditRepository = auditRepository;
        this.trackerRepository = trackerRepository;
        this.rankingRepository = rankingRepository;
        this.snapshotRepository = snapshotRepository;
        this.provider = provider;
    }

    @Transactional(readOnly = true)
    public OverviewResponse overview() {
        long totalAudits = auditRepository.count();
        Double average = totalAudits == 0
                ? 0.0
                : Math.round(auditRepository.averageSeoScore() * 10.0) / 10.0;

        List<SeoAuditEntity> recentAudits = auditRepository.findTop8ByOrderByCheckedAtDesc();
        Instant lastAuditAt = recentAudits.isEmpty() ? null : recentAudits.get(0).getCheckedAt();

        List<OverviewResponse.RecentAudit> recentAuditDtos = recentAudits.stream()
                .map(audit -> new OverviewResponse.RecentAudit(audit.getId().toString(), audit.getUrl(),
                        audit.getSeoScore(), audit.getCriticalCount(), audit.getWarningCount(), audit.getCheckedAt()))
                .toList();

        return new OverviewResponse(
                totalAudits,
                average,
                lastAuditAt,
                scoreDistribution(),
                recentAuditDtos,
                keywordSummary(),
                rankTrend(),
                domainSummary(),
                recentActivity(recentAudits));
    }

    private List<OverviewResponse.ScoreBucket> scoreDistribution() {
        List<Integer> scores = auditRepository.findAllScores();
        long low = scores.stream().filter(s -> s <= 49).count();
        long fair = scores.stream().filter(s -> s >= 50 && s <= 69).count();
        long good = scores.stream().filter(s -> s >= 70 && s <= 89).count();
        long excellent = scores.stream().filter(s -> s >= 90).count();
        return List.of(
                new OverviewResponse.ScoreBucket("0–49", low),
                new OverviewResponse.ScoreBucket("50–69", fair),
                new OverviewResponse.ScoreBucket("70–89", good),
                new OverviewResponse.ScoreBucket("90–100", excellent));
    }

    private OverviewResponse.KeywordSummary keywordSummary() {
        List<KeywordTrackerEntity> trackers = trackerRepository.findAll();
        long improved = 0;
        long declined = 0;
        long unchanged = 0;
        long notFound = 0;
        for (KeywordTrackerEntity tracker : trackers) {
            List<KeywordRankingEntity> history = rankingRepository.findByTrackerIdOrderByCheckedAtAsc(tracker.getId());
            if (history.isEmpty()) {
                continue;
            }
            KeywordRankingEntity latest = history.get(history.size() - 1);
            if (!latest.isFound() || latest.getPosition() == null) {
                notFound++;
                continue;
            }
            Integer previous = latest.getPreviousPosition();
            if (previous == null) {
                unchanged++;
            } else if (latest.getPosition() < previous) {
                improved++;
            } else if (latest.getPosition() > previous) {
                declined++;
            } else {
                unchanged++;
            }
        }
        return new OverviewResponse.KeywordSummary(trackers.size(), improved, declined, unchanged, notFound);
    }

    private List<OverviewResponse.RankTrendPoint> rankTrend() {
        List<KeywordRankingEntity> recent = rankingRepository.findTop40ByOrderByCheckedAtDesc();
        List<KeywordRankingEntity> ascending = new ArrayList<>(recent);
        ascending.sort(Comparator.comparing(KeywordRankingEntity::getCheckedAt));
        return ascending.stream()
                .map(ranking -> new OverviewResponse.RankTrendPoint(
                        ranking.getCheckedAt(),
                        ranking.getTracker().getKeyword(),
                        ranking.getPosition(),
                        ranking.isFound()))
                .toList();
    }

    private OverviewResponse.DomainSummary domainSummary() {
        SeoDataProvider domainProvider = provider.backlinkProvider();
        boolean configured = domainProvider.isConfigured();
        if (!configured) {
            return new OverviewResponse.DomainSummary(false, domainProvider.providerName(), domainProvider.source(),
                    null, domainProvider.metricName(), null, null, null, null);
        }
        List<DomainMetricSnapshotEntity> snapshots = snapshotRepository.findTop10ByOrderByRecordedAtDesc();
        if (snapshots.isEmpty()) {
            return new OverviewResponse.DomainSummary(true, domainProvider.providerName(), domainProvider.source(),
                    null, domainProvider.metricName(), null, null, null, null);
        }
        // The latest stored snapshot names its own provider: history may contain both
        // measured and estimated snapshots, and the dashboard must not relabel them.
        DomainMetricSnapshotEntity latest = snapshots.get(0);
        return new OverviewResponse.DomainSummary(true,
                ProviderData.providerNameOf(latest.getProvider()),
                ProviderData.sourceOf(latest.getProvider()),
                latest.getDomain(),
                latest.getMetricName(), latest.getDomainRank(), latest.getReferringDomains(), latest.getBacklinks(),
                latest.getRecordedAt());
    }

    private List<OverviewResponse.ActivityItem> recentActivity(List<SeoAuditEntity> recentAudits) {
        List<OverviewResponse.ActivityItem> activity = new ArrayList<>();
        for (SeoAuditEntity audit : recentAudits) {
            activity.add(new OverviewResponse.ActivityItem(
                    "audit",
                    "Audit completed for " + audit.getUrl() + " — score " + audit.getSeoScore(),
                    audit.getCheckedAt(),
                    "/audits/" + audit.getId()));
        }
        rankingRepository.findTop40ByOrderByCheckedAtDesc().stream()
                .limit(ACTIVITY_LIMIT)
                .forEach(ranking -> activity.add(new OverviewResponse.ActivityItem(
                        "keyword",
                        "Rank check for \"" + ranking.getTracker().getKeyword() + "\" — "
                                + (ranking.isFound() && ranking.getPosition() != null
                                ? "position " + ranking.getPosition()
                                : "not found in the first " + ranking.getDepthChecked() + " results"),
                        ranking.getCheckedAt(),
                        rankCheckerHref(ranking.getTracker()))));
        Optional<DomainMetricSnapshotEntity> latestSnapshot = snapshotRepository.findTop10ByOrderByRecordedAtDesc()
                .stream().findFirst();
        latestSnapshot.ifPresent(snapshot -> activity.add(new OverviewResponse.ActivityItem(
                "domain",
                (ProviderData.estimated(snapshot.getProvider()) ? "Estimated domain snapshot for "
                        : "Domain Rank snapshot for ") + snapshot.getDomain() + " — "
                        + (snapshot.getDomainRank() == null ? "no rank returned" : snapshot.getDomainRank()),
                snapshot.getRecordedAt(),
                "/domains")));

        activity.sort(Comparator.comparing(OverviewResponse.ActivityItem::at).reversed());
        return activity.stream().limit(ACTIVITY_LIMIT).toList();
    }

    private static String rankCheckerHref(KeywordTrackerEntity tracker) {
        return "/rank-checker?input=" + encode(tracker.getKeyword())
                + "&domain=" + encode(tracker.getTargetDomain())
                + "&country=" + encode(tracker.getLocationCode())
                + "&language=" + encode(tracker.getLanguageCode())
                + "&device=" + encode(tracker.getDevice());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public long countKeywords() {
        return trackerRepository.count();
    }

    @Transactional(readOnly = true)
    public long countRankings() {
        return rankingRepository.count();
    }
}
