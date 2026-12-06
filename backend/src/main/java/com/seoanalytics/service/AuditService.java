package com.seoanalytics.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.client.PageSpeedClient;
import com.seoanalytics.dto.AuditResponse;
import com.seoanalytics.dto.AuditSummaryResponse;
import com.seoanalytics.dto.ReaAnalytics;
import com.seoanalytics.entity.SeoAuditEntity;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.repository.SeoAuditRepository;
import com.seoanalytics.seo.PageFetcher;
import com.seoanalytics.seo.SeoAnalyzer;
import com.seoanalytics.seo.SeoCategory;
import com.seoanalytics.seo.SeoFinding;
import com.seoanalytics.seo.SeoScoringService;
import com.seoanalytics.seo.Severity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Orchestrates an on-page audit: fetch (SSRF-guarded), static analysis, optional runtime
 * metrics, weighted scoring, persistence.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);
    private static final int MAX_PAGE_SIZE = 100;
    private static final List<String> BASE_LIMITATIONS = List.of(
            "Analysis is based on the raw HTML fetched over HTTP. Client-side JavaScript was not executed, "
                    + "so dynamically injected content and attributes were not verified.",
            "Broken-link checks are limited to a small sample of same-origin internal links and are performed "
                    + "with HEAD requests; network failures are not reported as broken links.");

    private final PageFetcher pageFetcher;
    private final SeoAnalyzer analyzer;
    private final SeoScoringService scoringService;
    private final SeoAuditRepository repository;
    private final PageSpeedClient pageSpeedClient;
    private final ObjectMapper objectMapper;
    private final SecurityReaIntegrationService securityReaIntegrationService;

    public AuditService(PageFetcher pageFetcher, SeoAnalyzer analyzer, SeoScoringService scoringService,
                        SeoAuditRepository repository, PageSpeedClient pageSpeedClient, ObjectMapper objectMapper,
                        SecurityReaIntegrationService securityReaIntegrationService) {
        this.pageFetcher = pageFetcher;
        this.analyzer = analyzer;
        this.scoringService = scoringService;
        this.repository = repository;
        this.pageSpeedClient = pageSpeedClient;
        this.objectMapper = objectMapper;
        this.securityReaIntegrationService = securityReaIntegrationService;
    }

    public AuditResponse audit(String url) {
        PageFetcher.FetchedPage page = pageFetcher.fetch(url);
        SeoAnalyzer.AnalysisResult analysis = analyzer.analyze(page);

        List<SeoFinding> findings = new ArrayList<>(analysis.findings());
        boolean pageSpeedEnabled = applyPerformanceChecks(page, findings);
        SeoScoringService.ScoreResult score = scoringService.score(findings);
        ReaAnalytics rea = reaAnalytics(page);

        AuditResponse response = new AuditResponse(
                UUID.randomUUID().toString(),
                page.requestedUrl(),
                page.finalUrl(),
                page.status(),
                page.redirects().stream()
                        .map(hop -> new AuditResponse.Redirect(hop.from(), hop.to(), hop.status()))
                        .toList(),
                Instant.now(),
                score.overall(),
                new AuditResponse.Summary(
                        score.summary().critical(),
                        score.summary().warning(),
                        score.summary().passed(),
                        score.summary().info(),
                        score.summary().total(),
                        score.summary().errors(),
                        score.summary().warning(),
                        score.summary().notices(),
                        score.summary().unavailable()),
                score.categories().stream()
                        .map(category -> new AuditResponse.CategoryScore(category.key(), category.label(),
                                category.score(), category.weight(), 100))
                        .toList(),
                findings.stream().map(this::toDto).toList(),
                new AuditResponse.Technical(
                        analysis.technical().pageSizeBytes(),
                        analysis.technical().htmlLength(),
                        analysis.technical().elapsedMs(),
                        new AuditResponse.Images(analysis.technical().imagesTotal(), analysis.technical().imagesWithAlt()),
                        new AuditResponse.Links(analysis.technical().internalLinks(), analysis.technical().externalLinks(),
                                analysis.technical().brokenLinks(),
                                analysis.technical().brokenLinkDetails().stream()
                                        .map(link -> new AuditResponse.BrokenLink(link.url(), link.status(), link.reason()))
                                        .toList())),
                analysis.aiCrawlers().stream()
                        .map(crawler -> new AuditResponse.AiCrawler(crawler.key(), crawler.bot(), crawler.engine(),
                                crawler.surface(), crawler.status(), crawler.explicit(), crawler.rule(), crawler.note()))
                        .toList(),
                new AuditResponse.AnalysisScope(true, false, pageSpeedEnabled, BASE_LIMITATIONS),
                rea);

        SeoAuditEntity saved = repository.save(new SeoAuditEntity(
                UUID.fromString(response.id()),
                response.url(),
                response.finalUrl(),
                response.httpStatus(),
                response.seoScore(),
                response.summary().critical(),
                response.summary().warning(),
                response.summary().passed(),
                analysis.title(),
                serialize(response),
                response.checkedAt()));
        log.info("Audit stored id={} url={} score={}", saved.getId(), response.finalUrl(), response.seoScore());
        return response;
    }

    private ReaAnalytics reaAnalytics(PageFetcher.FetchedPage page) {
        try {
            return securityReaIntegrationService.reaForAudit(page);
        } catch (RuntimeException e) {
            log.warn("REA analytics could not be produced for url={}", page.finalUrl(), e);
            return null;
        }
    }

    private boolean applyPerformanceChecks(PageFetcher.FetchedPage page, List<SeoFinding> findings) {
        SeoCategory category = SeoCategory.PERFORMANCE;
        if (!pageSpeedClient.isConfigured()) {
            findings.add(new SeoFinding("pagespeed", category.key(), "Runtime performance", Severity.UNAVAILABLE,
                    "Google PageSpeed Insights is not configured, so runtime performance could not be measured. "
                            + "No performance values are reported.",
                    "Set PAGESPEED_API_KEY on the backend to enable runtime performance checks.",
                    null, null, SeoFinding.SOURCE_PAGESPEED, SeoFinding.REQUIRES_EXTERNAL, 3));
            addUnavailablePageSpeedChecks(findings);
            return false;
        }
        try {
            PageSpeedClient.PageSpeedResult result = pageSpeedClient.analyze(page.finalUrl(), true);
            if (result.seoScore() != null) {
                findings.add(pageSpeedFinding("pagespeed-seo", "PageSpeed SEO score",
                        scoreSeverity(result.seoScore(), 90, 70),
                        "Google PageSpeed Insights reports an SEO score of " + result.seoScore() + "/100 for this page.",
                        "The PageSpeed SEO category validates crawlability, metadata and mobile-friendliness.",
                        result.seoScore() < 90 ? "Review the PageSpeed Insights SEO opportunities." : null,
                        result.seoScore() + "/100", "90+/100", 3));
            } else {
                findings.add(unavailablePageSpeed("pagespeed-seo", "PageSpeed SEO score"));
            }
            if (result.performanceScore() != null) {
                findings.add(pageSpeedFinding("pagespeed-performance", "PageSpeed performance score",
                        scoreSeverity(result.performanceScore(), 90, 50),
                        "Google PageSpeed Insights reports a performance score of " + result.performanceScore()
                                + "/100 (mobile).",
                        "The performance score summarises measured runtime behaviour, not just static HTML size.",
                        result.performanceScore() < 90 ? "Improve Core Web Vitals highlighted by PageSpeed Insights." : null,
                        result.performanceScore() + "/100", "90+/100", 3));
            } else {
                findings.add(unavailablePageSpeed("pagespeed-performance", "PageSpeed performance score"));
            }
            addMetric(findings, "pagespeed-lcp", "Largest Contentful Paint", result.largestContentfulPaintMs(),
                    2500, 4000, " ms", "< 2500 ms",
                    "LCP measures when the largest visible element finishes rendering.",
                    "Optimise the hero image, server response and render-blocking resources.", 3);
            addDoubleMetric(findings, "pagespeed-cls", "Cumulative Layout Shift", result.cumulativeLayoutShift(),
                    0.1, 0.25, "", "<= 0.1",
                    "CLS measures unexpected layout movement that frustrates users.",
                    "Reserve space for images, ads and embeds; avoid injecting content above existing content.", 3);
            addMetric(findings, "pagespeed-tbt", "Total Blocking Time", result.totalBlockingTimeMs(),
                    200, 600, " ms", "< 200 ms",
                    "TBT measures main-thread work that delays response to user input.",
                    "Reduce long JavaScript tasks and defer non-critical scripts.", 2);
            addMetric(findings, "pagespeed-fcp", "First Contentful Paint", result.firstContentfulPaintMs(),
                    1800, 3000, " ms", "< 1800 ms",
                    "FCP measures when the first text or image is painted.",
                    "Improve server response, remove render-blocking resources and inline critical CSS.", 2);
            addMetric(findings, "pagespeed-ttfb", "Time to First Byte", result.timeToFirstByteMs(),
                    800, 1800, " ms", "< 800 ms",
                    "TTFB measures server and network latency before the browser receives the first byte.",
                    "Improve server caching, compression and origin response time.", 2);
            addMetric(findings, "pagespeed-speed-index", "Speed Index", result.speedIndexMs(),
                    3400, 5800, " ms", "< 3400 ms",
                    "Speed Index estimates how quickly visible content is populated.",
                    "Prioritise above-the-fold content and reduce blocking assets.", 2);
            addMetric(findings, "pagespeed-inp", "Interaction to Next Paint", result.interactionToNextPaintMs(),
                    200, 500, " ms", "< 200 ms",
                    "INP measures responsiveness across user interactions.",
                    "Break up long tasks and reduce third-party JavaScript work.", 2);
            if (result.opportunities() != null) {
                findings.add(pageSpeedFinding("pagespeed-opportunities", "PageSpeed opportunities",
                        result.opportunities() == 0 ? Severity.PASSED : Severity.INFO,
                        "PageSpeed Insights reports " + result.opportunities() + " performance opportunity(ies).",
                        "Opportunities are estimated savings that can improve loading metrics.",
                        result.opportunities() == 0 ? null : "Review the opportunity list and prioritise high-savings items.",
                        String.valueOf(result.opportunities()), "0 opportunities", 1));
            } else {
                findings.add(unavailablePageSpeed("pagespeed-opportunities", "PageSpeed opportunities"));
            }
            if (result.diagnostics() != null) {
                findings.add(pageSpeedFinding("pagespeed-diagnostics", "PageSpeed diagnostics",
                        Severity.INFO,
                        "PageSpeed Insights reports " + result.diagnostics() + " failing diagnostic audit(s).",
                        "Diagnostics explain the causes behind the measured metrics.",
                        result.diagnostics() == 0 ? null : "Review failed diagnostics and fix the highest-impact causes.",
                        String.valueOf(result.diagnostics()), "0 failing diagnostics", 1));
            } else {
                findings.add(unavailablePageSpeed("pagespeed-diagnostics", "PageSpeed diagnostics"));
            }
            boolean cwvPass = result.largestContentfulPaintMs() != null && result.largestContentfulPaintMs() <= 2500
                    && result.cumulativeLayoutShift() != null && result.cumulativeLayoutShift() <= 0.1
                    && (result.interactionToNextPaintMs() == null || result.interactionToNextPaintMs() <= 200);
            findings.add(pageSpeedFinding("cwv-pass", "Core Web Vitals",
                    cwvPass ? Severity.PASSED : Severity.WARNING,
                    cwvPass ? "The measured LCP, CLS and INP values pass the Core Web Vitals thresholds."
                            : "At least one measured Core Web Vital is outside the good threshold.",
                    "Core Web Vitals are page-experience signals used by search ranking systems.",
                    cwvPass ? null : "Prioritise the failing metric shown in the Core Web Vitals detail.",
                    cwvPass ? "pass" : "needs improvement", "all metrics good", 3));
            return true;
        } catch (ApiException e) {
            findings.add(new SeoFinding("pagespeed", category.key(), "Runtime performance", Severity.UNAVAILABLE,
                    "Runtime performance could not be measured: " + e.getMessage(),
                    e.code() == ErrorCode.PROVIDER_QUOTA_EXCEEDED
                            ? "The PageSpeed Insights quota was exhausted. Retry later or raise the quota."
                            : "Check the PAGESPEED_API_KEY configuration and provider availability.",
                    null, null, SeoFinding.SOURCE_PAGESPEED, SeoFinding.REQUIRES_EXTERNAL, 3));
            addUnavailablePageSpeedChecks(findings);
            return false;
        }
    }

    private static void addUnavailablePageSpeedChecks(List<SeoFinding> findings) {
        for (String[] check : List.of(
                new String[]{"pagespeed-seo", "PageSpeed SEO score"},
                new String[]{"pagespeed-performance", "PageSpeed performance score"},
                new String[]{"pagespeed-lcp", "Largest Contentful Paint"},
                new String[]{"pagespeed-cls", "Cumulative Layout Shift"},
                new String[]{"pagespeed-tbt", "Total Blocking Time"},
                new String[]{"pagespeed-fcp", "First Contentful Paint"},
                new String[]{"pagespeed-ttfb", "Time to First Byte"},
                new String[]{"pagespeed-speed-index", "Speed Index"},
                new String[]{"pagespeed-inp", "Interaction to Next Paint"},
                new String[]{"pagespeed-opportunities", "PageSpeed opportunities"},
                new String[]{"pagespeed-diagnostics", "PageSpeed diagnostics"})) {
            findings.add(unavailablePageSpeed(check[0], check[1]));
        }
        findings.add(unavailablePageSpeed("cwv-pass", "Core Web Vitals"));
    }

    private static SeoFinding unavailablePageSpeed(String id, String label) {
        return new SeoFinding(id, SeoCategory.PERFORMANCE.key(), label, Severity.UNAVAILABLE,
                "This runtime check was not measured because PageSpeed Insights is unavailable.",
                "Set PAGESPEED_API_KEY and retry the audit to measure Core Web Vitals.",
                null, null, SeoFinding.SOURCE_PAGESPEED, SeoFinding.REQUIRES_EXTERNAL, 3,
                "No runtime value is reported rather than an estimate.", List.of());
    }

    private static void addMetric(List<SeoFinding> findings, String id, String label, Integer value,
                                  int good, int warning, String unit, String expected, String why,
                                  String recommendation, int weight) {
        if (value == null) {
            findings.add(unavailablePageSpeed(id, label));
            return;
        }
        Severity severity = value <= good ? Severity.PASSED
                : value <= warning ? Severity.WARNING : Severity.CRITICAL;
        findings.add(pageSpeedFinding(id, label, severity,
                label + " is approximately " + value + unit + ".",
                why,
                severity == Severity.PASSED ? null : recommendation,
                value + unit, expected, weight));
    }

    private static void addDoubleMetric(List<SeoFinding> findings, String id, String label, Double value,
                                        double good, double warning, String unit, String expected, String why,
                                        String recommendation, int weight) {
        if (value == null) {
            findings.add(unavailablePageSpeed(id, label));
            return;
        }
        Severity severity = value <= good ? Severity.PASSED
                : value <= warning ? Severity.WARNING : Severity.CRITICAL;
        String actual = String.format(Locale.ROOT, "%.3f%s", value, unit);
        findings.add(pageSpeedFinding(id, label, severity,
                label + " is " + actual + ".",
                why,
                severity == Severity.PASSED ? null : recommendation,
                actual, expected, weight));
    }

    private static SeoFinding pageSpeedFinding(String id, String label, Severity severity, String message,
                                               String why, String recommendation, String actual, String expected,
                                               int weight) {
        return new SeoFinding(id, SeoCategory.PERFORMANCE.key(), label, severity, message, recommendation,
                actual, expected, SeoFinding.SOURCE_PAGESPEED, SeoFinding.REQUIRES_EXTERNAL, weight, why, List.of());
    }

    private static Severity scoreSeverity(int score, int good, int warning) {
        if (score >= good) {
            return Severity.PASSED;
        }
        return score >= warning ? Severity.WARNING : Severity.CRITICAL;
    }

    public AuditSummaryResponse.Page list(int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<SeoAuditEntity> result = repository.findAllByOrderByCheckedAtDesc(PageRequest.of(safePage, safeSize));
        List<AuditSummaryResponse> items = result.getContent().stream()
                .map(entity -> new AuditSummaryResponse(entity.getId().toString(), entity.getUrl(),
                        entity.getSeoScore(), entity.getCriticalCount(), entity.getWarningCount(),
                        entity.getCheckedAt()))
                .toList();
        return new AuditSummaryResponse.Page(items, safePage, safeSize, result.getTotalElements());
    }

    public AuditResponse get(String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            throw ApiException.notFound("No audit exists with id '" + id + "'.");
        }
        SeoAuditEntity entity = repository.findById(uuid)
                .orElseThrow(() -> ApiException.notFound("No audit exists with id '" + id + "'."));
        return read(entity);
    }

    /** Latest stored audit for an exact requested or final URL, used by the MCP surface. */
    public java.util.Optional<AuditResponse> findLatestByUrl(String url) {
        if (url == null || url.isBlank()) {
            return java.util.Optional.empty();
        }
        return repository.findFirstByUrlIgnoreCaseOrderByCheckedAtDesc(url.trim())
                .or(() -> repository.findFirstByFinalUrlIgnoreCaseOrderByCheckedAtDesc(url.trim()))
                .map(this::read);
    }

    private AuditResponse read(SeoAuditEntity entity) {
        try {
            return objectMapper.readValue(entity.getReportJson(), AuditResponse.class);
        } catch (JsonProcessingException e) {
            throw new ApiException(ErrorCode.INTERNAL, "The stored audit report could not be read.");
        }
    }

    private AuditResponse.Finding toDto(SeoFinding finding) {
        return new AuditResponse.Finding(
                finding.id(),
                finding.category(),
                finding.label(),
                finding.severity().json(),
                finding.priority().value(),
                finding.message(),
                finding.recommendation(),
                finding.actual(),
                finding.expected(),
                finding.source(),
                finding.requires(),
                finding.why(),
                finding.affected());
    }

    private String serialize(AuditResponse response) {
        try {
            return objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            throw new ApiException(ErrorCode.INTERNAL, "The audit report could not be stored.");
        }
    }

    static String normalizeUrlForLog(String url) {
        return url == null ? "" : url.toLowerCase(Locale.ROOT);
    }
}
