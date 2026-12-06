package com.seoanalytics.controller;

import com.seoanalytics.dto.AiVisibilityRequest;
import com.seoanalytics.dto.AiVisibilityResponse;
import com.seoanalytics.service.AiVisibilityService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ai-visibility")
public class AiVisibilityController {

    private final AiVisibilityService aiVisibilityService;

    public AiVisibilityController(AiVisibilityService aiVisibilityService) {
        this.aiVisibilityService = aiVisibilityService;
    }

    @PostMapping
    public AiVisibilityResponse analyze(@Valid @RequestBody AiVisibilityRequest request) {
        return aiVisibilityService.analyze(request.url());
    }
}
