package com.seoanalytics.client;

import com.seoanalytics.config.AppProperties;
import com.seoanalytics.util.Device;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Chooses the data provider per operation at request time.
 *
 * <p>Precedence is deliberate and documented in the README:</p>
 * <ul>
 *   <li><strong>Organic SERP:</strong> SerpApi first when configured, then DataForSEO.
 *       Both return measured results and are attempted through
 *       {@link SerpProviderFailover}. OpenAI is never used for keyword rankings.</li>
 *   <li><strong>Backlink/domain metrics:</strong> OpenAI first, then DataForSEO.
 *       SerpApi has no backlink index and is never selected for these lookups.</li>
 *   <li>When no organic provider is configured, the SerpApi client is used for the
 *       operation so the {@code PROVIDER_NOT_CONFIGURED} error names {@code SERP_API_KEY},
 *       the first measured provider an operator can enable.</li>
 * </ul>
 *
 * <p>{@link #isConfigured()} is true when any data provider is usable. The services
 * call {@link #organicSerpProvider()} or {@link #backlinkProvider()} before delegating,
 * so a SerpApi-only installation can track measured rankings without pretending it has
 * domain metrics.</p>
 */
@Component
@Primary
public class SeoProviderRouter implements SeoDataProvider {

    private final OpenAiClient openAiClient;
    private final DataForSeoClient dataForSeoClient;
    private final SerpApiClient serpApiClient;
    private final SerpProviderFailover serpFailover;

    /** Test/backwards-compatible constructor using conservative failover defaults. */
    public SeoProviderRouter(OpenAiClient openAiClient, DataForSeoClient dataForSeoClient,
                             SerpApiClient serpApiClient) {
        this(openAiClient, dataForSeoClient, serpApiClient,
                new SerpProviderFailover(serpApiClient, dataForSeoClient, ProviderPolicy.defaults()));
    }

    @Autowired
    public SeoProviderRouter(OpenAiClient openAiClient, DataForSeoClient dataForSeoClient,
                             SerpApiClient serpApiClient, AppProperties properties) {
        this(openAiClient, dataForSeoClient, serpApiClient,
                new SerpProviderFailover(serpApiClient, dataForSeoClient, ProviderPolicy.from(properties)));
    }

    private SeoProviderRouter(OpenAiClient openAiClient, DataForSeoClient dataForSeoClient,
                              SerpApiClient serpApiClient, SerpProviderFailover serpFailover) {
        this.openAiClient = openAiClient;
        this.dataForSeoClient = dataForSeoClient;
        this.serpApiClient = serpApiClient;
        this.serpFailover = serpFailover;
    }

    /** The provider that serves organic SERP lookups. */
    SeoDataProvider organicProvider() {
        if (serpApiClient.isConfigured()) {
            return serpApiClient;
        }
        if (dataForSeoClient.isConfigured()) {
            return dataForSeoClient;
        }
        return serpApiClient;
    }

    /** The provider that serves backlink/domain-metric lookups. */
    SeoDataProvider domainProvider() {
        if (openAiClient.isConfigured()) {
            return openAiClient;
        }
        if (dataForSeoClient.isConfigured()) {
            return dataForSeoClient;
        }
        return openAiClient;
    }

    /** The provider that will serve the next organic lookup. */
    SeoDataProvider active() {
        return organicProvider();
    }

    @Override
    public SeoDataProvider organicSerpProvider() {
        return organicProvider();
    }

    @Override
    public SeoDataProvider backlinkProvider() {
        return domainProvider();
    }

    @Override
    public String providerKey() {
        return active().providerKey();
    }

    @Override
    public String providerName() {
        return active().providerName();
    }

    @Override
    public String metricName() {
        return active().metricName();
    }

    @Override
    public String source() {
        return active().source();
    }

    @Override
    public boolean estimates() {
        return active().estimates();
    }

    @Override
    public boolean isConfigured() {
        return serpApiClient.isConfigured() || openAiClient.isConfigured() || dataForSeoClient.isConfigured();
    }

    @Override
    public List<String> missingProperties() {
        return active().missingProperties();
    }

    @Override
    public ProviderData.ProviderValue<ProviderData.SerpResult> organicSerp(String keyword, String targetDomain,
                                                                          String locationCode, String languageCode,
                                                                          Device device, int depth) {
        return serpFailover.fetch(keyword, targetDomain, locationCode, languageCode, device, depth);
    }

    @Override
    public ProviderData.ProviderValue<ProviderData.BacklinkSummary> backlinkSummary(String domain) {
        return domainProvider().backlinkSummary(domain);
    }
}
