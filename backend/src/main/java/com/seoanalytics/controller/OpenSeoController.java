package com.seoanalytics.controller;

import com.seoanalytics.dto.openseo.BacklinkMetricsRequest;
import com.seoanalytics.dto.openseo.BacklinkMetricsResponse;
import com.seoanalytics.dto.openseo.DomainOverviewRequest;
import com.seoanalytics.dto.openseo.DomainOverviewResponse;
import com.seoanalytics.service.OpenSeoIntegrationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Validated
@RestController
@RequestMapping("/api/openseo")
public class OpenSeoController {
    private final OpenSeoIntegrationService service;

    public OpenSeoController(OpenSeoIntegrationService service) {
        this.service = service;
    }

    @PostMapping("/domain-overview")
    public DomainOverviewResponse analyzeDomain(@Valid @RequestBody DomainOverviewRequest request) {
        return service.analyzeDomain(request.domain(), request.location(), request.language());
    }

    @GetMapping("/domain-overview")
    public DomainOverviewResponse getDomainOverview(
            @RequestParam @NotBlank @Size(max = 255) String domain,
            @RequestParam(required = false) @Size(max = 64) String location,
            @RequestParam(required = false) @Size(max = 64) String language) {
        return service.getDomainOverview(domain, location, language);
    }

    @PostMapping("/backlinks")
    public BacklinkMetricsResponse analyzeBacklinks(@Valid @RequestBody BacklinkMetricsRequest request) {
        return service.analyzeBacklinks(request.domain());
    }

    @GetMapping("/backlinks")
    public BacklinkMetricsResponse getBacklinks(
            @RequestParam @NotBlank @Size(max = 255) String domain) {
        return service.getBacklinks(domain);
    }
}