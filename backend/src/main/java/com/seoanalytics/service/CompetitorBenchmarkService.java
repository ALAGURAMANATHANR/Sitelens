package com.seoanalytics.service;

import com.seoanalytics.dto.AuditResponse;
import com.seoanalytics.dto.CompetitorBenchmarkRequest;
import com.seoanalytics.dto.CompetitorBenchmarkResponse;
import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Runs independent audits for a primary site and its competitors in parallel, then
 * projects the evidence into one comparison matrix. The full audit reports remain
 * available through their returned ids, so the matrix is a view rather than a second
 * source of truth.
 */
@Service
public class CompetitorBenchmarkService {

    private static final Logger log = LoggerFactory.getLogger(CompetitorBenchmarkService.class);
    private static final List<String> LIMITATIONS = List.of(
            "Every site is audited independently from its current public HTML. Client-side JavaScript is not "
                    + "executed, so dynamically injected content is not compared.",
            "Core Web Vitals are only measured when PAGESPEED_API_KEY is configured; otherwise they are reported "
                    + "as unavailable rather than estimated.",
            "Broken-link checks use a bounded sample of same-origin links and HEAD requests; network failures are "
                    + "reported as unreachable, not broken.",
            "AI crawler access shows robots.txt permission for the audited URL path only. It does not establish "
                    + "citation, ranking or answer inclusion.");

    private final AuditService auditService;
    private final TaskExecutor executor;

    public CompetitorBenchmarkService(AuditService auditService,
                                      @Qualifier("benchmarkExecutor") TaskExecutor executor) {
        this.auditService = auditService;
        this.executor = executor;
    }

    public CompetitorBenchmarkResponse benchmark(CompetitorBenchmarkRequest request) {
        List<Input> inputs = new ArrayList<>();
        inputs.add(new Input("primary", request.primaryUrl().trim()));
        for (String competitor : request.competitorUrls()) {
            inputs.add(new Input("competitor", competitor.trim()));
        }
        Set<String> seen = new HashSet<>();
        for (Input input : inputs) {
            if (!seen.add(normalize(input.url()))) {
                throw ApiException.invalid("Each primary and competitor URL must be unique.",
                        java.util.Map.of("duplicateUrl", input.url()));
            }
        }

        List<CompletableFuture<CompetitorBenchmarkResponse.CompetitorResult>> futures = inputs.stream()
                .map(input -> CompletableFuture.supplyAsync(() -> measure(input), executor))
                .toList();
        List<CompetitorBenchmarkResponse.CompetitorResult> results = futures.stream()
                .map(CompletableFuture::join)
                .toList();
        return new CompetitorBenchmarkResponse(Instant.now(), results, LIMITATIONS);
    }

    private CompetitorBenchmarkResponse.CompetitorResult measure(Input input) {
        try {
            AuditResponse report = auditService.audit(input.url());
            return new CompetitorBenchmarkResponse.CompetitorResult(
                    input.role(),
                    report.url(),
                    report.finalUrl(),
                    domainOf(report.finalUrl()),
                    report.id(),
                    report.checkedAt(),
                    true,
                    report.seoScore(),
                    issues(report),
                    coreWebVitals(report),
                    report.aiCrawlers() == null ? List.of() : report.aiCrawlers().stream()
                            .map(crawler -> new CompetitorBenchmarkResponse.AiCrawler(crawler.key(),
                                    crawler.bot(), crawler.engine(), crawler.surface(), crawler.status(),
                                    crawler.explicit(), crawler.rule(), crawler.note()))
                            .toList(),
                    crawlerSummary(report),
                    null);
        } catch (ApiException e) {
            return failed(input, e.code(), e.getMessage());
        } catch (RuntimeException e) {
            log.warn("competitor-audit-failed url={} error={}", input.url(), e.getClass().getSimpleName());
            return failed(input, ErrorCode.INTERNAL, "The audit for this site could not be completed.");
        }
    }

    private static CompetitorBenchmarkResponse.CompetitorResult failed(Input input, ErrorCode code,
                                                                       String message) {
        return new CompetitorBenchmarkResponse.CompetitorResult(
                input.role(), input.url(), null, domainOf(input.url()), null, null, false, null, null,
                new CompetitorBenchmarkResponse.CoreWebVitals(null, null, null, "unavailable", false),
                List.of(), new CompetitorBenchmarkResponse.CrawlerSummary(0, 0, 0, 0),
                new CompetitorBenchmarkResponse.Failure(code.name(), message));
    }

    private static CompetitorBenchmarkResponse.IssueCounts issues(AuditResponse report) {
        int errors = 0;
        int warnings = 0;
        int notices = 0;
        int unavailable = 0;
        for (AuditResponse.Finding finding : report.findings()) {
            switch (finding.priority()) {
                case "error" -> errors++;
                case "warning" -> warnings++;
                case "notice" -> notices++;
                case "unavailable" -> unavailable++;
                default -> {
                    // Passed findings are intentionally omitted from the comparison counts.
                }
            }
        }
        return new CompetitorBenchmarkResponse.IssueCounts(errors, warnings, notices, unavailable);
    }

    private static CompetitorBenchmarkResponse.CoreWebVitals coreWebVitals(AuditResponse report) {
        String lcp = actualOf(report, "pagespeed-lcp");
        String cls = actualOf(report, "pagespeed-cls");
        String inp = actualOf(report, "pagespeed-inp");
        String status = priorityOf(report, "cwv-pass");
        boolean available = lcp != null || cls != null || inp != null;
        return new CompetitorBenchmarkResponse.CoreWebVitals(lcp, cls, inp,
                status == null ? "unavailable" : status, available);
    }

    private static String actualOf(AuditResponse report, String id) {
        return report.findings().stream()
                .filter(finding -> id.equals(finding.id()))
                .map(AuditResponse.Finding::actual)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(null);
    }

    private static String priorityOf(AuditResponse report, String id) {
        return report.findings().stream()
                .filter(finding -> id.equals(finding.id()))
                .map(AuditResponse.Finding::priority)
                .findFirst()
                .orElse(null);
    }

    private static CompetitorBenchmarkResponse.CrawlerSummary crawlerSummary(AuditResponse report) {
        if (report.aiCrawlers() == null || report.aiCrawlers().isEmpty()) {
            return new CompetitorBenchmarkResponse.CrawlerSummary(0, 0, 0, 0);
        }
        int allowed = 0;
        int blocked = 0;
        for (AuditResponse.AiCrawler crawler : report.aiCrawlers()) {
            if ("allowed".equals(crawler.status())) {
                allowed++;
            } else if ("blocked".equals(crawler.status())) {
                blocked++;
            }
        }
        return new CompetitorBenchmarkResponse.CrawlerSummary(allowed, blocked,
                report.aiCrawlers().size() - allowed - blocked, report.aiCrawlers().size());
    }

    private static String domainOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String normalize(String url) {
        String value = url == null ? "" : url.trim().toLowerCase(Locale.ROOT);
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private record Input(String role, String url) {
    }
}
