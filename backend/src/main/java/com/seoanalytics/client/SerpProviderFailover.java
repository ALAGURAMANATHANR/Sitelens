package com.seoanalytics.client;

import com.seoanalytics.exception.ApiException;
import com.seoanalytics.exception.ErrorCode;
import com.seoanalytics.util.Device;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * Ordered SERP provider chain with bounded retries, per-provider failover, circuit
 * breaking and a local token bucket.
 *
 * <p>Only measured providers are attempted (SerpApi, then DataForSEO). There is no
 * language-model estimate fallback for keyword rankings. The returned value carries the
 * provider that actually answered so persistence never records the primary provider for
 * a secondary provider's result.</p>
 */
public final class SerpProviderFailover {

    private static final Logger log = LoggerFactory.getLogger(SerpProviderFailover.class);

    private final List<SeoDataProvider> measuredProviders;
    private final ProviderPolicy policy;
    private final Map<String, CircuitBreaker> breakers = new ConcurrentHashMap<>();
    private final Map<String, TokenBucket> buckets = new ConcurrentHashMap<>();

    public SerpProviderFailover(SerpApiClient serpApi, DataForSeoClient dataForSeo, ProviderPolicy policy) {
        this(List.of(serpApi, dataForSeo), policy);
    }

    public SerpProviderFailover(List<SeoDataProvider> measuredProviders, ProviderPolicy policy) {
        this.measuredProviders = measuredProviders == null ? List.of() : List.copyOf(measuredProviders);
        this.policy = policy == null ? ProviderPolicy.defaults() : policy;
    }

    /** Fetches an organic SERP, failing over across configured providers. */
    public ProviderData.ProviderValue<ProviderData.SerpResult> fetch(
            String keyword, String targetDomain, String locationCode, String languageCode,
            Device device, int depth) {
        List<ProviderData.ProviderValue.Attempt> attempts = new ArrayList<>();
        boolean measuredConfigured = false;

        for (SeoDataProvider provider : measuredProviders) {
            if (provider == null || !provider.isConfigured()) {
                continue;
            }
            measuredConfigured = true;
            ProviderData.ProviderValue<ProviderData.SerpResult> value =
                    tryProvider(provider, keyword, targetDomain, locationCode, languageCode, device, depth,
                            attempts, !attempts.isEmpty());
            if (value != null) {
                return value;
            }
        }

        if (!measuredConfigured) {
            // Preserve the documented PROVIDER_NOT_CONFIGURED error and its missing
            // property name by delegating to the first measured provider. The router
            // selects SerpApi for this diagnostic path, which names SERP_API_KEY.
            if (measuredProviders.isEmpty()) {
                throw ApiException.providerNotConfigured("No measured SERP provider is configured.",
                        Map.of("provider", "serpapi", "missingProperties", List.of("SERP_API_KEY"),
                                "howToFix", "Set SERP_API_KEY or the DataForSEO credentials on the backend "
                                        + "and restart the service. Keyword rankings use measured providers only."));
            }
            return measuredProviders.get(0).organicSerp(keyword, targetDomain, locationCode,
                    languageCode, device, depth);
        }

        throw exhausted(attempts);
    }

    /**
     * Attempts one provider. Returns null when the provider is skipped or all attempts
     * fail; the caller decides whether to fail over or surface the aggregate failure.
     */
    private ProviderData.ProviderValue<ProviderData.SerpResult> tryProvider(
            SeoDataProvider provider, String keyword, String targetDomain, String locationCode,
            String languageCode, Device device, int depth,
            List<ProviderData.ProviderValue.Attempt> attempts, boolean fallback) {
        String providerKey = provider.providerKey();
        CircuitBreaker breaker = breakers.computeIfAbsent(providerKey,
                ignored -> new CircuitBreaker(policy.circuitFailureThreshold(), policy.circuitCooldownMs()));
        if (!breaker.allowRequest()) {
            attempts.add(new ProviderData.ProviderValue.Attempt(providerKey, provider.providerName(),
                    false, "CIRCUIT_OPEN", 0));
            log.warn("serp-provider circuit_open provider={}", providerKey);
            return null;
        }

        TokenBucket bucket = buckets.computeIfAbsent(providerKey,
                ignored -> new TokenBucket(policy.requestsPerMinute()));
        boolean failed = false;
        for (int attempt = 1; attempt <= policy.maxAttempts(); attempt++) {
            if (!bucket.tryAcquire()) {
                attempts.add(new ProviderData.ProviderValue.Attempt(providerKey, provider.providerName(),
                        false, "RATE_LIMITED", 0));
                log.warn("serp-provider local_rate_limit provider={} attempt={}", providerKey, attempt);
                break;
            }

            long start = System.nanoTime();
            try {
                ProviderData.ProviderValue<ProviderData.SerpResult> value = provider.organicSerp(
                        keyword, targetDomain, locationCode, languageCode, device, depth);
                long durationMs = elapsedMs(start);
                breaker.onSuccess();
                attempts.add(new ProviderData.ProviderValue.Attempt(providerKey, provider.providerName(),
                        true, null, durationMs));
                return new ProviderData.ProviderValue<>(value.value(), value.cached(), providerKey,
                        provider.providerName(), provider.source(), fallback,
                        List.copyOf(attempts));
            } catch (ApiException failure) {
                failed = true;
                long durationMs = elapsedMs(start);
                attempts.add(new ProviderData.ProviderValue.Attempt(providerKey, provider.providerName(),
                        false, failure.code().name(), durationMs));
                log.warn("serp-provider failed provider={} attempt={} code={} durationMs={}",
                        providerKey, attempt, failure.code(), durationMs);
                if (!retryable(failure.code()) || attempt >= policy.maxAttempts()) {
                    break;
                }
                sleep(policy.retryBackoffMs());
            } catch (RuntimeException failure) {
                failed = true;
                long durationMs = elapsedMs(start);
                attempts.add(new ProviderData.ProviderValue.Attempt(providerKey, provider.providerName(),
                        false, ErrorCode.INTERNAL.name(), durationMs));
                log.warn("serp-provider failed provider={} attempt={} code={} durationMs={}",
                        providerKey, attempt, ErrorCode.INTERNAL, durationMs);
                if (attempt >= policy.maxAttempts()) {
                    break;
                }
                sleep(policy.retryBackoffMs());
            }
        }
        if (failed) {
            breaker.onFailure();
        }
        return null;
    }

    private ApiException exhausted(List<ProviderData.ProviderValue.Attempt> attempts) {
        boolean allQuota = !attempts.isEmpty() && attempts.stream()
                .allMatch(attempt -> "PROVIDER_QUOTA_EXCEEDED".equals(attempt.errorCode())
                        || "RATE_LIMITED".equals(attempt.errorCode()));
        boolean allTimeout = !attempts.isEmpty() && attempts.stream()
                .allMatch(attempt -> "PROVIDER_TIMEOUT".equals(attempt.errorCode()));
        ErrorCode code = allQuota ? ErrorCode.PROVIDER_QUOTA_EXCEEDED
                : allTimeout ? ErrorCode.PROVIDER_TIMEOUT : ErrorCode.PROVIDER_ERROR;

        List<Map<String, Object>> attemptViews = attempts.stream()
                .map(attempt -> {
                    Map<String, Object> view = new LinkedHashMap<>();
                    view.put("provider", attempt.providerKey());
                    view.put("providerName", attempt.providerName());
                    view.put("success", attempt.success());
                    view.put("errorCode", attempt.errorCode());
                    view.put("durationMs", attempt.durationMs());
                    return view;
                })
                .toList();
        String providers = measuredProviders.stream()
                .filter(SeoDataProvider::isConfigured)
                .map(SeoDataProvider::providerName)
                .collect(Collectors.joining(", "));
        if (providers.isBlank()) {
            providers = "measured SERP provider";
        }
        log.warn("serp-provider exhausted providers={} attempts={}", providers, attemptViews);
        return new ClientException(code, "All configured SERP providers failed.",
                Map.of(
                        "providers", providers,
                        "attempts", attemptViews,
                        "howToFix", "Check provider credentials, quota, network access and the circuit "
                                + "breaker state, then retry. Keyword rankings never substitute an estimate "
                                + "for a measured result."));
    }

    private static boolean retryable(ErrorCode code) {
        return code == ErrorCode.PROVIDER_TIMEOUT
                || code == ErrorCode.PROVIDER_ERROR
                || code == ErrorCode.UPSTREAM_FETCH_FAILED;
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    private static void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    /** Per-provider, per-instance circuit breaker. */
    private static final class CircuitBreaker {
        private final int failureThreshold;
        private final long cooldownMs;
        private int failures;
        private long openedAt;
        private boolean open;

        private CircuitBreaker(int failureThreshold, long cooldownMs) {
            this.failureThreshold = Math.max(1, failureThreshold);
            this.cooldownMs = Math.max(0, cooldownMs);
        }

        synchronized boolean allowRequest() {
            if (!open) {
                return true;
            }
            if (System.currentTimeMillis() - openedAt >= cooldownMs) {
                // Half-open: allow one probe. A failure re-opens the circuit; success closes it.
                open = false;
                failures = failureThreshold;
                return true;
            }
            return false;
        }

        synchronized void onSuccess() {
            failures = 0;
            open = false;
        }

        synchronized void onFailure() {
            failures++;
            if (failures >= failureThreshold) {
                open = true;
                openedAt = System.currentTimeMillis();
            }
        }
    }

    /** Per-provider, per-instance token bucket. A limit of zero means unlimited. */
    private static final class TokenBucket {
        private final int capacity;
        private final double refillPerNano;
        private double tokens;
        private long lastRefill;

        private TokenBucket(int requestsPerMinute) {
            this.capacity = requestsPerMinute <= 0 ? 0 : requestsPerMinute;
            this.refillPerNano = capacity == 0 ? 0 : capacity / 60_000_000_000.0;
            this.tokens = capacity;
            this.lastRefill = System.nanoTime();
        }

        synchronized boolean tryAcquire() {
            if (capacity == 0) {
                return true;
            }
            long now = System.nanoTime();
            double refill = (now - lastRefill) * refillPerNano;
            if (refill > 0) {
                tokens = Math.min(capacity, tokens + refill);
                lastRefill = now;
            }
            if (tokens >= 1) {
                tokens -= 1;
                return true;
            }
            return false;
        }
    }
}
