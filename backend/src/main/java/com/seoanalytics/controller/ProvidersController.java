package com.seoanalytics.controller;

import com.seoanalytics.dto.ProviderStatusResponse;
import com.seoanalytics.service.ProviderStatusService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ProvidersController {

    private final ProviderStatusService providerStatusService;

    public ProvidersController(ProviderStatusService providerStatusService) {
        this.providerStatusService = providerStatusService;
    }

    @GetMapping("/providers")
    public ProviderStatusResponse providers() {
        return providerStatusService.status();
    }
}
