package com.seoanalytics.service;

import com.seoanalytics.client.DataForSeoClient;
import com.seoanalytics.client.OpenAiClient;
import com.seoanalytics.client.ProviderData;
import com.seoanalytics.client.SeoDataProvider;
import com.seoanalytics.dto.openseo.BacklinkMetricsResponse;
import com.seoanalytics.dto.openseo.DomainOverviewResponse;
import com.seoanalytics.entity.openseo.OpenSeoBacklinkMetricsEntity;
import com.seoanalytics.entity.openseo.OpenSeoDomainOverviewEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.openseo.OpenSeoBacklinkMetricsRepository;
import com.seoanalytics.repository.openseo.OpenSeoDomainOverviewRepository;
import com.seoanalytics.seo.UrlGuard;
import com.seoanalytics.util.Domains;
import com.seoanalytics.util.Locations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class OpenSeoIntegrationService {
    private static final Logger log = LoggerFactory.getLogger(OpenSeoIntegrationService.class);
    private static final String SOURCE_UNAVAILABLE = "unavailable";
    private static final String STATUS_UNAVAILABLE = "UNAVAILABLE";

    private final OpenAiClient openAiClient;
    private final DataForSeoClient dataForSeoClient;
    private final UrlGuard urlGuard;
    private final OpenSeoDomainOverviewRepository overviewRepository;
    private final OpenSeoBacklinkMetricsRepository backlinkRepository;

    public OpenSeoIntegrationService(OpenAiClient openAiClient, DataForSeoClient dataForSeoClient, UrlGuard urlGuard,
                                     OpenSeoDomainOverviewRepository overviewRepository,
                                     OpenSeoBacklinkMetricsRepository backlinkRepository) {
        this.openAiClient = openAiClient;
        this.dataForSeoClient = dataForSeoClient;
        this.urlGuard = urlGuard;
        this.overviewRepository = overviewRepository;
        this.backlinkRepository = backlinkRepository;
    }

    @Transactional
    public DomainOverviewResponse analyzeDomain(String rawDomain, String rawLocation, String rawLanguage) {
        Market market = resolveMarket(rawLocation, rawLanguage);
        Lookup lookup = lookup(rawDomain);
        ProviderData.BacklinkSummary metrics = lookup.metrics();
        OrganicMetrics organicMetrics = lookupOrganicMetrics(lookup.domain(), market);
        Instant fetchedAt = lookup.fetchedAt();
        overviewRepository.save(new OpenSeoDomainOverviewEntity(UUID.randomUUID(), lookup.domain(), lookup.providerKey(),
                lookup.source(), lookup.status(), metrics == null ? null : metrics.domainRank(),
                metrics == null ? null : metrics.referringDomains(), metrics == null ? null : metrics.backlinks(),
                metrics == null ? null : metrics.referringPages(), lookup.unavailableReason(),
                market.location().code(), market.language().code(), organicMetrics.traffic(),
                organicMetrics.keywords(), organicMetrics.provider(), organicMetrics.source(),
                organicMetrics.status(), organicMetrics.unavailableReason(), fetchedAt));
        backlinkRepository.save(toBacklinkEntity(lookup));
        return toOverviewResponse(lookup, market, organicMetrics);
    }

    @Transactional(readOnly = true)
    public DomainOverviewResponse getDomainOverview(String rawDomain, String rawLocation, String rawLanguage) {
        String domain = validateDomain(rawDomain);
        Market market = resolveMarket(rawLocation, rawLanguage);
        OpenSeoDomainOverviewEntity entity = overviewRepository
                .findFirstByDomainAndLocationCodeAndLanguageCodeOrderByFetchedAtDesc(
                        domain, market.location().code(), market.language().code())
                .orElseThrow(() -> ApiException.notFound("No OpenSEO domain overview has been recorded for this domain."));
        return new DomainOverviewResponse(entity.getDomain(), entity.getAuthorityScore(), entity.getReferringDomains(),
                entity.getBacklinks(), entity.getReferringPages(), entity.getProvider(), entity.getSource(),
                entity.getStatus(), entity.getFetchedAt(), entity.getUnavailableReason(), notesFor(entity.getStatus()),
                entity.getLocationCode(), entity.getLanguageCode(), entity.getOrganicTraffic(),
                entity.getOrganicKeywords(), entity.getOrganicProvider(), entity.getOrganicSource(),
                entity.getOrganicStatus(), entity.getOrganicUnavailableReason());
    }

    @Transactional
    public BacklinkMetricsResponse analyzeBacklinks(String rawDomain) {
        Lookup lookup = lookup(rawDomain);
        backlinkRepository.save(toBacklinkEntity(lookup));
        return toBacklinkResponse(lookup);
    }

    @Transactional(readOnly = true)
    public BacklinkMetricsResponse getBacklinks(String rawDomain) {
        String domain = validateDomain(rawDomain);
        OpenSeoBacklinkMetricsEntity entity = backlinkRepository.findFirstByDomainOrderByFetchedAtDesc(domain)
                .orElseThrow(() -> ApiException.notFound("No OpenSEO backlink metrics have been recorded for this domain."));
        return new BacklinkMetricsResponse(entity.getDomain(), entity.getReferringDomains(), entity.getBacklinks(),
                entity.getReferringPages(), entity.getOutboundDomains(), entity.getToxicityScore(), entity.getProvider(),
            entity.getSource(), entity.getStatus(), entity.getFetchedAt(), notesFor(entity.getStatus()));
    }

    private Lookup lookup(String rawDomain) {
        String domain = validateDomain(rawDomain);
        Instant fetchedAt = Instant.now();
        List<SeoDataProvider> providers = List.of(openAiClient, dataForSeoClient);
        boolean configured = false;
        for (SeoDataProvider provider : providers) {
            if (!provider.isConfigured()) {
                continue;
            }
            configured = true;
            try {
                ProviderData.ProviderValue<ProviderData.BacklinkSummary> value = provider.backlinkSummary(domain);
                return new Lookup(domain, provider.providerKey(), provider.source(), value.cached() ? "CACHED" : "LIVE",
                        value.value(), fetchedAt, null, List.of());
            } catch (RuntimeException error) {
                log.warn("OpenSEO domain provider failed provider={} domain={} code={}", provider.providerKey(), domain,
                        error instanceof ApiException apiError ? apiError.getCode() : ErrorCode.PROVIDER_ERROR);
            }
        }
        String reason = configured ? "All configured domain providers are temporarily unavailable."
                : "No domain-metrics provider is configured.";
        return new Lookup(domain, null, SOURCE_UNAVAILABLE, STATUS_UNAVAILABLE, null, fetchedAt, reason,
                List.of(reason));
    }

    private String validateDomain(String rawDomain) {
        String domain = Domains.normalize(rawDomain);
        urlGuard.validate("https://" + domain);
        return domain;
    }

    private OrganicMetrics lookupOrganicMetrics(String domain, Market market) {
        if (!dataForSeoClient.isConfigured()) {
            return OrganicMetrics.unavailable(
                    "DataForSEO is not configured for organic domain metrics.");
        }
        try {
            ProviderData.ProviderValue<ProviderData.DomainOverview> value = dataForSeoClient.domainOverview(
                    domain, market.location().code(), market.language().code());
            ProviderData.DomainOverview metrics = value.value();
            return new OrganicMetrics(metrics.organicTraffic(), metrics.organicKeywords(),
                    value.providerKey(), value.source(), value.cached() ? "CACHED" : "LIVE", null);
        } catch (RuntimeException error) {
            log.warn("OpenSEO organic metrics provider failed domain={} code={}", domain,
                    error instanceof ApiException apiError ? apiError.getCode() : ErrorCode.PROVIDER_ERROR);
            return OrganicMetrics.unavailable(
                    "DataForSEO organic domain metrics are temporarily unavailable.");
        }
    }

    private static Market resolveMarket(String rawLocation, String rawLanguage) {
        String locationInput = rawLocation == null || rawLocation.isBlank() ? "2840" : rawLocation;
        String languageInput = rawLanguage == null || rawLanguage.isBlank() ? "en" : rawLanguage;
        Locations.Location location = Locations.resolveLocation(locationInput)
                .orElseThrow(() -> ApiException.invalid("Unsupported location '" + locationInput + "'."));
        Locations.Language language = Locations.resolveLanguage(languageInput)
                .orElseThrow(() -> ApiException.invalid("Unsupported language '" + languageInput + "'."));
        return new Market(location, language);
    }

    private OpenSeoBacklinkMetricsEntity toBacklinkEntity(Lookup lookup) {
        ProviderData.BacklinkSummary metrics = lookup.metrics();
        return new OpenSeoBacklinkMetricsEntity(UUID.randomUUID(), lookup.domain(), lookup.providerKey(), lookup.source(),
                lookup.status(), metrics == null ? null : metrics.referringDomains(),
                metrics == null ? null : metrics.backlinks(), metrics == null ? null : metrics.referringPages(),
                null, null, lookup.fetchedAt());
    }

    private DomainOverviewResponse toOverviewResponse(Lookup lookup, Market market, OrganicMetrics organicMetrics) {
        ProviderData.BacklinkSummary metrics = lookup.metrics();
        return new DomainOverviewResponse(lookup.domain(), metrics == null ? null : metrics.domainRank(),
                metrics == null ? null : metrics.referringDomains(), metrics == null ? null : metrics.backlinks(),
                metrics == null ? null : metrics.referringPages(), lookup.providerKey(), lookup.source(), lookup.status(),
                lookup.fetchedAt(), lookup.unavailableReason(), lookup.notes(), market.location().code(),
                market.language().code(), organicMetrics.traffic(), organicMetrics.keywords(),
                organicMetrics.provider(), organicMetrics.source(), organicMetrics.status(),
                organicMetrics.unavailableReason());
    }

    private BacklinkMetricsResponse toBacklinkResponse(Lookup lookup) {
        ProviderData.BacklinkSummary metrics = lookup.metrics();
        return new BacklinkMetricsResponse(lookup.domain(), metrics == null ? null : metrics.referringDomains(),
                metrics == null ? null : metrics.backlinks(), metrics == null ? null : metrics.referringPages(), null,
                null, lookup.providerKey(), lookup.source(), lookup.status(), lookup.fetchedAt(), lookup.notes());
    }

    private List<String> notesFor(String status) {
        return STATUS_UNAVAILABLE.equals(status)
                ? List.of("Domain metrics are unavailable because no provider supplied them.")
                : List.of();
    }

    private record Lookup(String domain, String providerKey, String source, String status,
                          ProviderData.BacklinkSummary metrics, Instant fetchedAt,
                          String unavailableReason, List<String> notes) {
        private Lookup {
            notes = notes == null ? List.of() : List.copyOf(notes);
        }
    }

    private record Market(Locations.Location location, Locations.Language language) {
    }

    private record OrganicMetrics(Long traffic, Long keywords, String provider, String source,
                                  String status, String unavailableReason) {
        private static OrganicMetrics unavailable(String reason) {
            return new OrganicMetrics(null, null, null, SOURCE_UNAVAILABLE, STATUS_UNAVAILABLE, reason);
        }
    }
}