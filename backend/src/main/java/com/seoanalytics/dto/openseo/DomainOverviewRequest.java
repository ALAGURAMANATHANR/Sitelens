package com.seoanalytics.dto.openseo;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DomainOverviewRequest(
        @NotBlank(message = "A domain is required.")
        @Size(max = 255, message = "The domain must be at most 255 characters.")
        String domain,
        @Size(max = 64, message = "The location must be at most 64 characters.")
        String location,
        @Size(max = 64, message = "The language must be at most 64 characters.")
        String language) {
}