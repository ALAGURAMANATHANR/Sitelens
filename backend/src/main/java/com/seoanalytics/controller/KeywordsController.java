package com.seoanalytics.controller;

import com.seoanalytics.dto.KeywordCheckJobResponse;
import com.seoanalytics.dto.KeywordHistoryResponse;
import com.seoanalytics.dto.KeywordListResponse;
import com.seoanalytics.dto.KeywordRankRequest;
import com.seoanalytics.dto.KeywordRankResponse;
import com.seoanalytics.service.KeywordCheckJobService;
import com.seoanalytics.service.KeywordRankService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class KeywordsController {

    private final KeywordRankService keywordRankService;
    private final KeywordCheckJobService keywordCheckJobService;

    public KeywordsController(KeywordRankService keywordRankService,
                              KeywordCheckJobService keywordCheckJobService) {
        this.keywordRankService = keywordRankService;
        this.keywordCheckJobService = keywordCheckJobService;
    }

    @PostMapping("/keyword-rank")
    public KeywordRankResponse check(@Valid @RequestBody KeywordRankRequest request) {
        return keywordRankService.check(new KeywordRankService.KeywordRankRequestValues(
                request.keyword(), request.domain(), request.location(), request.language(), request.device()));
    }

    @PostMapping("/keywords/check-now")
    public ResponseEntity<KeywordCheckJobResponse> checkNow(@Valid @RequestBody KeywordRankRequest request) {
        KeywordCheckJobResponse job = keywordCheckJobService.submit(
                new KeywordRankService.KeywordRankRequestValues(request.keyword(), request.domain(),
                        request.location(), request.language(), request.device()));
        return ResponseEntity.accepted()
                .location(URI.create("/api/keywords/check-now/" + job.jobId()))
                .body(job);
    }

    @GetMapping("/keywords/check-now/{jobId}")
    public KeywordCheckJobResponse checkNowStatus(@PathVariable UUID jobId) {
        return keywordCheckJobService.get(jobId);
    }

    @GetMapping("/keywords")
    public KeywordListResponse list() {
        return new KeywordListResponse(keywordRankService.list());
    }

    @GetMapping("/keywords/{keywordKey}/history")
    public KeywordHistoryResponse history(
            @PathVariable String keywordKey,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        return keywordRankService.history(keywordKey, from, to);
    }
}
