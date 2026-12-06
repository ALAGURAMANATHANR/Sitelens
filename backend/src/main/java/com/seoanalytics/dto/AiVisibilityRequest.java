package com.seoanalytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiVisibilityRequest(
        @NotBlank(message = "A URL is required.")
        @Size(max = 2048, message = "The URL must be at most 2048 characters.")
        String url) {
}
