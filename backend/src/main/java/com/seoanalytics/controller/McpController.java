package com.seoanalytics.controller;

import com.seoanalytics.dto.McpAuditReportResponse;
import com.seoanalytics.dto.McpBrokenLinksResponse;
import com.seoanalytics.dto.McpManifestResponse;
import com.seoanalytics.dto.McpSiteHealthResponse;
import com.seoanalytics.service.McpService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mcp")
public class McpController {

    private final McpService mcpService;

    public McpController(McpService mcpService) {
        this.mcpService = mcpService;
    }

    @GetMapping("/manifest")
    public McpManifestResponse manifest() {
        return mcpService.manifest();
    }

    @GetMapping("/site-health")
    public McpSiteHealthResponse siteHealth(@RequestParam(required = false) String auditId,
                                            @RequestParam(required = false) String url) {
        return mcpService.siteHealth(auditId, url);
    }

    @GetMapping("/broken-links")
    public McpBrokenLinksResponse brokenLinks(@RequestParam(required = false) String auditId,
                                              @RequestParam(required = false) String url) {
        return mcpService.brokenLinks(auditId, url);
    }

    @GetMapping("/audit-report")
    public McpAuditReportResponse auditReport(@RequestParam(required = false) String auditId,
                                              @RequestParam(required = false) String url) {
        return mcpService.auditReport(auditId, url);
    }
}
