package com.seoanalytics.client;

import com.seoanalytics.config.AppProperties;

/**
 * Bounded retry/failover policy for measured SERP providers.
 *
 * <p>Defaults are deliberately conservative: two attempts per provider, a short retry
 * backoff, a three-failure circuit threshold and a one-minute cooldown. These are
 * per-process safeguards, not a replacement for a distributed rate limiter when the
 * service runs on multiple nodes.</p>
 */
public record ProviderPolicy(int maxAttempts, long retryBackoffMs, int circuitFailureThreshold,
                             long circuitCooldownMs, int requestsPerMinute) {

    public static ProviderPolicy defaults() {
        return new ProviderPolicy(2, 150, 3, 60_000, 60);
    }

    /** Reads the policy from configuration, tolerating a missing provider block in tests. */
    public static ProviderPolicy from(AppProperties properties) {
        if (properties == null || properties.provider() == null) {
            return defaults();
        }
        AppProperties.Provider configured = properties.provider();
        return new ProviderPolicy(
                positive(configured.maxAttempts(), 1),
                Math.max(0, configured.retryBackoffMs()),
                positive(configured.circuitFailureThreshold(), 1),
                Math.max(0, configured.circuitCooldownMs()),
                Math.max(0, configured.requestsPerMinute()));
    }

    private static int positive(int value, int fallback) {
        return value > 0 ? value : fallback;
    }
}
