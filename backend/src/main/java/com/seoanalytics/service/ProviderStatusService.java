package com.seoanalytics.service;

import com.seoanalytics.client.DataForSeoClient;
import com.seoanalytics.client.OpenAiClient;
import com.seoanalytics.client.PageSpeedClient;
import com.seoanalytics.client.SerpApiClient;
import com.seoanalytics.dto.ProviderStatusResponse;
import com.seoanalytics.dto.ProviderStatusResponse.Provider;
import com.seoanalytics.dto.ProviderStatusResponse.ProviderEntry;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Reports which external providers are configured so the UI can show explicit
 * "not configured" states instead of pretending data exists.
 *
 * <p>It also reports which provider is active for each operation and whether its
 * figures are estimates, so the UI never presents OpenAI estimates as measured SERP
 * or backlink data. SerpApi can be active for organic rank while OpenAI or DataForSEO
 * remains active for domain metrics.</p>
 */
@Service
public class ProviderStatusService {

    private final OpenAiClient openAiClient;
    private final DataForSeoClient dataForSeoClient;
    private final SerpApiClient serpApiClient;
    private final PageSpeedClient pageSpeedClient;
    private final Environment environment;

    public ProviderStatusService(OpenAiClient openAiClient, DataForSeoClient dataForSeoClient,
                                 SerpApiClient serpApiClient, PageSpeedClient pageSpeedClient,
                                 Environment environment) {
        this.openAiClient = openAiClient;
        this.dataForSeoClient = dataForSeoClient;
        this.serpApiClient = serpApiClient;
        this.pageSpeedClient = pageSpeedClient;
        this.environment = environment;
    }

    public ProviderStatusResponse status() {
        boolean openAiConfigured = openAiClient.isConfigured();
        boolean dataForSeoConfigured = dataForSeoClient.isConfigured();
        boolean serpApiConfigured = serpApiClient.isConfigured();
        boolean pageSpeedConfigured = pageSpeedClient.isConfigured();
        boolean postgres = isPostgres();

        String openAiReason = openAiConfigured
                ? "Used for explicitly labelled domain-authority estimates only. OpenAI is never used "
                + "for keyword-rank checks. Values are language-model estimates, not measured Google "
                + "SERP or backlink data. Backlink counts are unavailable."
                : "Set OPENAI_API_KEY (and optionally OPENAI_MODEL) on the backend to enable estimated "
                + "domain authority metrics. Keyword rankings do not use OpenAI.";
        String dataForSeoReason = dataForSeoConfigured
                ? "Measured Google organic SERP results and domain metrics. Used as the measured rank "
                + "failover when SerpApi is unavailable or rate-limited."
                : "Set DATAFORSEO_LOGIN and DATAFORSEO_PASSWORD on the backend to enable measured "
                + "domain metrics and a measured rank failover.";
        String serpApiReason = serpApiConfigured
                ? "Primary measured Google organic provider for keyword-rank lookups. SerpApi does not "
                + "provide backlink or domain-authority metrics; configure DataForSEO or OpenAI for those."
                : "Set SERP_API_KEY on the backend to enable measured Google organic keyword-rank "
                + "lookups. SerpApi does not provide backlink or domain-authority metrics.";
        String pageSpeedReason = pageSpeedConfigured ? null
                : "Set PAGESPEED_API_KEY on the backend to add runtime performance checks to audits. "
                + "On-page audits work without it.";
        String databaseName = postgres ? "PostgreSQL (Supabase)" : "Embedded H2 database";
        String databaseReason = postgres ? null
                : "Running on the embedded H2 fallback. Set SPRING_DATASOURCE_URL, "
                + "SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD to use Supabase/PostgreSQL.";

        String activeProvider = serpApiConfigured ? SerpApiClient.PROVIDER_KEY
                : dataForSeoConfigured ? DataForSeoClient.PROVIDER_KEY : null;
        String activeDomainProvider = openAiConfigured ? OpenAiClient.PROVIDER_KEY
                : dataForSeoConfigured ? DataForSeoClient.PROVIDER_KEY : null;

        Provider openAi = new Provider(OpenAiClient.PROVIDER_NAME, openAiConfigured, true, openAiReason);
        Provider dataForSeo = new Provider(DataForSeoClient.PROVIDER_NAME, dataForSeoConfigured, false,
                dataForSeoReason);
        Provider serpApi = new Provider(SerpApiClient.PROVIDER_NAME, serpApiConfigured, false, serpApiReason);
        Provider pageSpeed = new Provider(PageSpeedClient.PROVIDER_NAME, pageSpeedConfigured, false, pageSpeedReason);
        Provider database = new Provider(databaseName, true, false, databaseReason);

        List<ProviderEntry> providers = List.of(
                new ProviderEntry(OpenAiClient.PROVIDER_KEY, OpenAiClient.PROVIDER_NAME, openAiConfigured, true,
                        openAiReason),
                new ProviderEntry(DataForSeoClient.PROVIDER_KEY, DataForSeoClient.PROVIDER_NAME, dataForSeoConfigured,
                        false, dataForSeoReason),
                new ProviderEntry(SerpApiClient.PROVIDER_KEY, SerpApiClient.PROVIDER_NAME, serpApiConfigured, false,
                        serpApiReason),
                new ProviderEntry("pagespeed", PageSpeedClient.PROVIDER_NAME, pageSpeedConfigured, false,
                        pageSpeedReason),
                new ProviderEntry("database", databaseName, true, false, databaseReason));

        return new ProviderStatusResponse(openAi, dataForSeo, serpApi, pageSpeed, database, activeProvider,
                activeDomainProvider, providers);
    }

    private boolean isPostgres() {
        String url = environment.getProperty("spring.datasource.url", "");
        return url != null && url.toLowerCase().startsWith("jdbc:postgresql");
    }
}
