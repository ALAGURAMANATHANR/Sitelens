package com.seoanalytics.controller;

import com.seoanalytics.dto.DomainRatingRequest;
import com.seoanalytics.dto.DomainRatingResponse;
import com.seoanalytics.service.DomainRatingService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/domain-rating")
public class DomainRatingController {

    private final DomainRatingService domainRatingService;

    public DomainRatingController(DomainRatingService domainRatingService) {
        this.domainRatingService = domainRatingService;
    }

    @PostMapping
    public DomainRatingResponse rate(@Valid @RequestBody DomainRatingRequest request) {
        return domainRatingService.rate(request.domain());
    }
}
