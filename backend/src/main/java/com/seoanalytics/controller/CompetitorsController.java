package com.seoanalytics.controller;

import com.seoanalytics.dto.CompetitorBenchmarkRequest;
import com.seoanalytics.dto.CompetitorBenchmarkResponse;
import com.seoanalytics.service.CompetitorBenchmarkService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/competitors")
public class CompetitorsController {

    private final CompetitorBenchmarkService benchmarkService;

    public CompetitorsController(CompetitorBenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    @PostMapping("/benchmark")
    public CompetitorBenchmarkResponse benchmark(@Valid @RequestBody CompetitorBenchmarkRequest request) {
        return benchmarkService.benchmark(request);
    }
}
