package com.seoanalytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DomainRatingRequest(
        @NotBlank(message = "A domain is required.")
        @Size(max = 255, message = "The domain must be at most 255 characters.")
        String domain) {
}
