package com.seoanalytics.controller;

import com.seoanalytics.dto.SecurityScanRequest;
import com.seoanalytics.dto.SecurityScanResponse;
import com.seoanalytics.service.SecurityReaIntegrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/security")
public class SecurityController {

    private final SecurityReaIntegrationService securityReaIntegrationService;

    public SecurityController(SecurityReaIntegrationService securityReaIntegrationService) {
        this.securityReaIntegrationService = securityReaIntegrationService;
    }

    @PostMapping("/scan")
    public SecurityScanResponse scan(@Valid @RequestBody SecurityScanRequest request) {
        return securityReaIntegrationService.scanSecurity(request.url());
    }
}
