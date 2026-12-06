package com.seoanalytics.dto;

import java.util.List;

/**
 * Provider configuration status so the UI can render "not configured" states instead of
 * assuming data exists.
 *
 * <p>The response exposes the documented per-provider objects ({@code openai},
 * {@code dataForSeo}, {@code serpApi}, {@code pageSpeed}, {@code database}) plus a flat
 * {@code providers} list keyed by provider id so clients can iterate uniformly.
 * {@code estimates} marks providers whose figures are estimates rather than
 * measurements.</p>
 *
 * <p>Provider choice is per operation: {@code activeProvider} names the measured
 * provider used for the next organic rank lookup ({@code serpapi},
 * {@code dataforseo}, or {@code null}), while {@code activeDomainProvider} names the
 * provider used for backlink/domain metrics ({@code openai}, {@code dataforseo}, or
 * {@code null}). OpenAI never appears in {@code activeProvider}; SerpApi never appears
 * in {@code activeDomainProvider}.</p>
 */
public record ProviderStatusResponse(
        Provider openai,
        Provider dataForSeo,
        Provider serpApi,
        Provider pageSpeed,
        Provider database,
        String activeProvider,
        String activeDomainProvider,
        List<ProviderEntry> providers) {

    /** Documented provider object. {@code estimates} is true for AI-estimated data. */
    public record Provider(String displayName, boolean configured, boolean estimates, String reason) {
    }

    /** Flat list entry adding the stable provider key used for lookups. */
    public record ProviderEntry(String key, String displayName, boolean configured, boolean estimates,
                                String reason) {
    }
}
