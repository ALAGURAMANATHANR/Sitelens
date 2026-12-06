package com.seoanalytics.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import com.seoanalytics.auth.StrongPasswordPolicy;

public record PasswordResetConfirmRequest(
        @NotBlank @Size(max = 128) String token,
        @NotBlank @Size(min = 12, max = 128)
        @Pattern(regexp = StrongPasswordPolicy.VALIDATION_REGEX,
                message = StrongPasswordPolicy.VALIDATION_MESSAGE)
        String newPassword) {
}