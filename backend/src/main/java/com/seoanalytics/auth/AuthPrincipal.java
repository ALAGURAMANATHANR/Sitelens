package com.seoanalytics.auth;

import java.util.UUID;

public record AuthPrincipal(UUID userId, String email, boolean supabase) {
	public AuthPrincipal(UUID userId, String email) {
		this(userId, email, false);
	}
}