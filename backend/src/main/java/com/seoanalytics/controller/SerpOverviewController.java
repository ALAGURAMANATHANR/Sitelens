package com.seoanalytics.controller;

import com.seoanalytics.dto.SerpOverviewResponse;
import com.seoanalytics.service.SerpOverviewService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/serp")
public class SerpOverviewController {

    private final SerpOverviewService overviewService;

    public SerpOverviewController(SerpOverviewService overviewService) {
        this.overviewService = overviewService;
    }

    /**
     * Returns the current rank, delta and SERP feature breakdown for all tracked
     * keywords, one keyword ({@code keywordKey}) or one target domain.
     */
    @GetMapping("/overview")
    public SerpOverviewResponse overview(
            @RequestParam(required = false) String keywordKey,
            @RequestParam(required = false) String domain) {
        return overviewService.overview(keywordKey, domain);
    }
}
