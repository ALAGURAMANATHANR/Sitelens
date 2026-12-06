package com.seoanalytics.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record KeywordRankRequest(
        @NotBlank(message = "A keyword is required.")
        @Size(max = 255, message = "The keyword must be at most 255 characters.")
        String keyword,

        @NotBlank(message = "A target domain is required.")
        @Size(max = 255, message = "The domain must be at most 255 characters.")
        String domain,

        @NotBlank(message = "A location is required.")
        @Size(max = 64, message = "The location must be at most 64 characters.")
        String location,

        @NotBlank(message = "A language is required.")
        @Size(max = 64, message = "The language must be at most 64 characters.")
        String language,

        @NotBlank(message = "A device is required (Desktop or Mobile).")
        @Size(max = 16, message = "The device must be at most 16 characters.")
        String device) {
}
