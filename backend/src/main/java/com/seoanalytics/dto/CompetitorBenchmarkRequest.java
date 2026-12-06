package com.seoanalytics.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CompetitorBenchmarkRequest(
        @NotBlank(message = "A primary URL is required.")
        @Size(max = 2048, message = "The primary URL must be at most 2048 characters.")
        String primaryUrl,

        @NotEmpty(message = "Add at least one competitor URL.")
        @Size(max = 3, message = "At most three competitor URLs are supported.")
        @Valid
        List<@NotBlank(message = "Competitor URLs cannot be blank.")
             @Size(max = 2048, message = "Each competitor URL must be at most 2048 characters.")
             String> competitorUrls) {
}
