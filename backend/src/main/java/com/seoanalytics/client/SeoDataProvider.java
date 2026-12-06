package com.seoanalytics.client;

import com.seoanalytics.util.Device;

import java.util.List;

/**
 * Abstraction over the providers that can answer keyword-rank and domain-metric
 * questions. The on-page audit deliberately does <strong>not</strong> use this interface:
 * it stays a local HTTP + jsoup operation with no external provider dependency.
 *
 * <p>Implementations must report their provenance through {@link #source()} and
 * {@link #estimates()} so callers can label estimated values explicitly.</p>
 *
 * <p>Providers do not all support both operations. SerpApi serves measured organic
 * SERPs but has no backlink index, while OpenAI and DataForSEO can supply domain
 * metrics. Routers therefore override {@link #organicSerpProvider()} and
 * {@link #backlinkProvider()} so each service asks for the correct capability.</p>
 */
public interface SeoDataProvider {

    /** Stable provider key stored with every observation, e.g. {@code dataforseo}. */
    String providerKey();

    /** Human-readable provider name shown in API responses and the UI. */
    String providerName();

    /** Name of the domain metric the provider returns, e.g. {@code Domain Rank}. */
    String metricName();

    /** Provenance label for this provider's values, e.g. {@code openai-estimate}. */
    String source();

    /** True when values from this provider are estimates rather than measurements. */
    boolean estimates();

    boolean isConfigured();

    /** Environment variables that must be set to make this provider usable. */
    List<String> missingProperties();

    /**
     * Looks up the target domain for a keyword. DataForSEO and SerpApi return real
     * organic items and the caller matches the domain; OpenAI returns a single
     * estimated item. The target domain is passed explicitly so an estimating provider
     * can reason about the correct site without inventing a full SERP.
     */
    ProviderData.ProviderValue<ProviderData.SerpResult> organicSerp(
            String keyword, String targetDomain, String locationCode, String languageCode,
            Device device, int depth);

    /** Fetches (or estimates) the backlink / authority summary for a domain. */
    ProviderData.ProviderValue<ProviderData.BacklinkSummary> backlinkSummary(String domain);

    /**
     * Provider that should serve organic SERP lookups. A router overrides this to
     * select a SERP-capable provider; ordinary providers return themselves.
     */
    default SeoDataProvider organicSerpProvider() {
        return this;
    }

    /**
     * Provider that should serve backlink/domain-metric lookups. A router overrides
     * this to skip providers such as SerpApi that have no backlink index.
     */
    default SeoDataProvider backlinkProvider() {
        return this;
    }
}
