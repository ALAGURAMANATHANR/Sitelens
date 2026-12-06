package com.seoanalytics.service;

import com.seoanalytics.dto.AuditResponse;
import com.seoanalytics.dto.McpAuditReportResponse;
import com.seoanalytics.dto.McpBrokenLinksResponse;
import com.seoanalytics.dto.McpManifestResponse;
import com.seoanalytics.dto.McpSiteHealthResponse;
import com.seoanalytics.exception.ApiException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Read-only projections of stored audits for coding agents. These are deliberately
 * separate from the mutating audit endpoint: an agent must first run an audit, then
 * query the evidence without silently starting new network work.
 */
@Service
public class McpService {

    private static final List<String> LIMITATIONS = List.of(
            "The MCP surface is read-only and returns audits already stored by SiteLens.",
            "Run POST /api/audits (or POST /api/competitors/benchmark) before querying a URL for the first time.",
            "AI crawler entries describe robots.txt permission only; they do not establish citations or rankings.");

    private final AuditService auditService;

    public McpService(AuditService auditService) {
        this.auditService = auditService;
    }

    public McpManifestResponse manifest() {
        return new McpManifestResponse(
                "sitelens",
                "1.0.0",
                "Read-only SiteLens site health, broken links and audit report tools.",
                "JSON over HTTP; call the endpoints directly or register them as MCP tools in a bridge.",
                List.of(
                        new McpManifestResponse.Tool(
                                "sitelens_site_health",
                                "Return the compact health summary, issue counts, category scores and AI crawler "
                                        + "summary for the latest stored audit.",
                                "GET", "/api/mcp/site-health",
                                List.of(
                                        new McpManifestResponse.Parameter("auditId", "query", false,
                                                "Stored audit UUID. Takes precedence over url."),
                                        new McpManifestResponse.Parameter("url", "query", false,
                                                "Exact requested or final URL of the latest stored audit.")),
                                "McpSiteHealthResponse"),
                        new McpManifestResponse.Tool(
                                "sitelens_broken_links",
                                "Return the broken-link sample captured by an audit. Older reports may only have a "
                                        + "count and no detailed items.",
                                "GET", "/api/mcp/broken-links",
                                List.of(
                                        new McpManifestResponse.Parameter("auditId", "query", false,
                                                "Stored audit UUID. Takes precedence over url."),
                                        new McpManifestResponse.Parameter("url", "query", false,
                                                "Exact requested or final URL of the latest stored audit.")),
                                "McpBrokenLinksResponse"),
                        new McpManifestResponse.Tool(
                                "sitelens_audit_report",
                                "Return the complete stored audit report, including all findings and evidence.",
                                "GET", "/api/mcp/audit-report",
                                List.of(
                                        new McpManifestResponse.Parameter("auditId", "query", false,
                                                "Stored audit UUID. Takes precedence over url."),
                                        new McpManifestResponse.Parameter("url", "query", false,
                                                "Exact requested or final URL of the latest stored audit.")),
                                "McpAuditReportResponse")),
                LIMITATIONS);
    }

    public McpSiteHealthResponse siteHealth(String auditId, String url) {
        AuditResponse report = resolve(auditId, url);
        List<McpSiteHealthResponse.Issue> topIssues = report.findings().stream()
                .filter(finding -> "error".equals(finding.priority()) || "warning".equals(finding.priority()))
                .limit(8)
                .map(finding -> new McpSiteHealthResponse.Issue(finding.id(), finding.label(),
                        finding.priority(), finding.message(), finding.recommendation()))
                .toList();
        return new McpSiteHealthResponse(
                report.id(),
                report.url(),
                report.finalUrl(),
                report.checkedAt(),
                report.seoScore(),
                report.summary(),
                report.categories(),
                crawlerSummary(report),
                topIssues,
                new McpSiteHealthResponse.Endpoints(
                        "/api/mcp/audit-report?auditId=" + report.id(),
                        "/api/mcp/broken-links?auditId=" + report.id()));
    }

    public McpBrokenLinksResponse brokenLinks(String auditId, String url) {
        AuditResponse report = resolve(auditId, url);
        AuditResponse.Links links = report.technical() == null ? null : report.technical().links();
        int brokenCount = links == null ? 0 : links.broken();
        List<McpBrokenLinksResponse.Item> items = links == null || links.brokenItems() == null
                ? List.of()
                : links.brokenItems().stream()
                        .map(item -> new McpBrokenLinksResponse.Item(item.url(), item.status(), item.reason()))
                        .toList();
        boolean detailed = links != null && links.brokenItems() != null;
        String note = detailed
                ? "Broken links are a bounded sample of same-origin links checked with HEAD requests."
                : "This audit predates detailed broken-link capture, so only the count is available. "
                        + "Run a new audit to get item-level evidence.";
        return new McpBrokenLinksResponse(report.id(), report.url(), report.finalUrl(), report.checkedAt(),
                brokenCount, detailed, items, note);
    }

    public McpAuditReportResponse auditReport(String auditId, String url) {
        AuditResponse report = resolve(auditId, url);
        return new McpAuditReportResponse("sitelens_audit_report", report.id(), report);
    }

    private AuditResponse resolve(String auditId, String url) {
        if (auditId != null && !auditId.isBlank()) {
            return auditService.get(auditId.trim());
        }
        if (url != null && !url.isBlank()) {
            return auditService.findLatestByUrl(url)
                    .orElseThrow(() -> ApiException.notFound(
                            "No stored audit exists for that URL. Run POST /api/audits first."));
        }
        throw ApiException.invalid("Provide either auditId or url.");
    }

    private static McpSiteHealthResponse.CrawlerSummary crawlerSummary(AuditResponse report) {
        if (report.aiCrawlers() == null || report.aiCrawlers().isEmpty()) {
            return new McpSiteHealthResponse.CrawlerSummary(0, 0, 0, 0);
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
        return new McpSiteHealthResponse.CrawlerSummary(allowed, blocked,
                report.aiCrawlers().size() - allowed - blocked, report.aiCrawlers().size());
    }
}
