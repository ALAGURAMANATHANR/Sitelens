package com.seoanalytics.dto.auth;

import java.time.Instant;
import java.util.UUID;

public record AuthUserResponse(UUID id, String email, Instant createdAt) {
}