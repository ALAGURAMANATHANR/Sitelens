package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.config.AppProperties;
import com.seoanalytics.dto.DomainRatingResponse;
import com.seoanalytics.dto.ReaAnalytics;
import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.repository.DomainMetricSnapshotRepository;
import com.seoanalytics.util.Domains;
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
 * Domain authority metrics backed by the active {@link SeoDataProvider}.
 *
 * <p>DataForSEO returns a measured "Domain Rank". OpenAI can only estimate a 0–100
 * authority score and cannot supply referring-domain or backlink counts, so those
 * fields are stored and returned as {@code null} and the response carries
 * {@code source = openai-estimate}. SerpApi is not a backlink provider and is never
 * selected for this operation. The metric is never labelled Moz Domain Authority.
 * Snapshots and history are partitioned by provider, so estimated and measured values
 * are never mixed in one series.</p>
 */
@Service
public class DomainRatingService {

    private static final Logger log = LoggerFactory.getLogger(DomainRatingService.class);

    private static final List<String> MEASURED_NOTES = List.of(
            "Domain Rank is DataForSEO's proprietary metric and is not Moz Domain Authority.",
            "Values are stored as provider snapshots; repeated checks of the same domain are de-duplicated.",
            "Missing metrics are returned as null rather than estimated.");

    private static final List<String> ESTIMATED_NOTES = List.of(
            "Estimated by OpenAI from general knowledge; this is not a measured backlink index.",
            "OpenAI cannot measure referring-domain or backlink counts, so those values are null.",
            "The estimated Domain Rank (0-100) is not Moz Domain Authority.");

    private final SeoDataProvider provider;
    private final DomainMetricSnapshotRepository repository;
    private final AppProperties properties;
    private final SecurityReaIntegrationService securityReaIntegrationService;

    public DomainRatingService(SeoDataProvider provider, DomainMetricSnapshotRepository repository,
                               AppProperties properties, SecurityReaIntegrationService securityReaIntegrationService) {
        this.provider = provider;
        this.repository = repository;
        this.properties = properties;
        this.securityReaIntegrationService = securityReaIntegrationService;
    }

    public DomainRatingResponse rate(String rawDomain) {
        String domain = Domains.normalize(rawDomain);
        SeoDataProvider lookupProvider = provider.backlinkProvider();
        if (!lookupProvider.isConfigured()) {
            throw ApiException.providerNotConfigured(lookupProvider.providerName() + " is not configured.", Map.of(
                    "provider", lookupProvider.providerKey(),
                    "missingProperties", lookupProvider.missingProperties(),
                    "domain", domain,
                    "howToFix", howToFix(lookupProvider)));
        }

        String providerKey = lookupProvider.providerKey();
        Optional<DomainMetricSnapshotEntity> latest = repository
                .findFirstByDomainAndProviderOrderByRecordedAtDesc(domain, providerKey);
        Instant now = Instant.now();
        if (latest.isPresent() && latest.get().getRecordedAt()
                .isAfter(now.minus(properties.domain().dedupeWindowMs(), ChronoUnit.MILLIS))) {
            log.info("Domain snapshot reused domain={} provider={} recordedAt={}", domain, providerKey,
                    latest.get().getRecordedAt());
            return toResponse(domain, latest.get(), "cached");
        }

        ProviderData.ProviderValue<ProviderData.BacklinkSummary> value = lookupProvider.backlinkSummary(domain);
        ProviderData.BacklinkSummary summary = value.value();
        Instant recordedAt = now.truncatedTo(ChronoUnit.SECONDS);
        DomainMetricSnapshotEntity snapshot = repository.save(new DomainMetricSnapshotEntity(
                UUID.randomUUID(),
                domain,
                providerKey,
                lookupProvider.metricName(),
                summary.domainRank(),
                summary.referringDomains(),
                summary.backlinks(),
                summary.referringPages(),
                recordedAt,
                recordedAt));
        log.info("Domain snapshot stored domain={} provider={} rank={} estimated={}", domain, providerKey,
                summary.domainRank(), lookupProvider.estimates());
        return toResponse(domain, snapshot, value.cached() ? "cached" : "live");
    }

    private DomainRatingResponse toResponse(String domain, DomainMetricSnapshotEntity snapshot, String freshness) {
        String storedProvider = snapshot.getProvider();
        List<DomainRatingResponse.HistoryPoint> history = repository
                .findByDomainAndProviderOrderByRecordedAtAsc(domain, storedProvider).stream()
                .map(point -> new DomainRatingResponse.HistoryPoint(point.getRecordedAt(), point.getDomainRank(),
                        point.getReferringDomains(), point.getBacklinks(),
                        ProviderData.sourceOf(point.getProvider())))
                .toList();
        ReaAnalytics rea;
        try {
            rea = securityReaIntegrationService.reaForDomain(domain, snapshot);
        } catch (RuntimeException e) {
            log.warn("REA valuation could not be produced domain={} provider={}", domain, storedProvider, e);
            rea = null;
        }
        return new DomainRatingResponse(
                domain,
                ProviderData.providerNameOf(storedProvider),
                storedProvider,
                ProviderData.sourceOf(storedProvider),
                snapshot.getMetricName(),
                new DomainRatingResponse.Metrics(snapshot.getDomainRank(), snapshot.getReferringDomains(),
                        snapshot.getBacklinks(), snapshot.getReferringPages()),
                history,
                snapshot.getFetchedAt(),
                freshness,
                notesFor(storedProvider),
                rea);
    }

    private static List<String> notesFor(String providerKey) {
        return ProviderData.estimated(providerKey) ? ESTIMATED_NOTES : MEASURED_NOTES;
    }

    private String howToFix(SeoDataProvider lookupProvider) {
        List<String> missing = lookupProvider.missingProperties();
        if (missing.isEmpty()) {
            return "Configure a data provider on the backend and restart the service.";
        }
        String capability = "openai".equals(lookupProvider.providerKey())
                ? "OpenAI returns labelled estimates."
                : "DataForSEO returns measured domain metrics.";
        return "Set " + String.join(" and ", missing) + " on the backend and restart the service. "
                + capability + " SerpApi only provides organic SERP results.";
    }
}
