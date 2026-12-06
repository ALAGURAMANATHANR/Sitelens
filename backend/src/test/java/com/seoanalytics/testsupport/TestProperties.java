package com.seoanalytics.testsupport;

import com.seoanalytics.config.AppProperties;

import java.util.List;

/**
 * Builds {@link AppProperties} instances for unit tests without booting the context.
 */
public final class TestProperties {

    private TestProperties() {
    }

    public static AppProperties defaults() {
        return build("", "", "", "");
    }

    public static AppProperties withDataForSeoCredentials() {
        return build("test-login", "test-password", "", "");
    }

    public static AppProperties withOpenAi() {
        return build("", "", "test-openai-key", "");
    }

    public static AppProperties withSerpApi() {
        return build("", "", "", "test-serpapi-key");
    }

    public static AppProperties withScheduler(AppProperties.Scheduler scheduler) {
        AppProperties base = defaults();
        return new AppProperties(base.cors(), base.dataforseo(), base.serpapi(), base.openai(),
                base.pagespeed(), base.audit(), base.cache(), base.keyword(), base.provider(), scheduler,
                base.domain(), base.rateLimit());
    }

    public static AppProperties build(String dataForSeoLogin, String dataForSeoPassword, String openAiKey) {
        return build(dataForSeoLogin, dataForSeoPassword, openAiKey, "");
    }

    public static AppProperties build(String dataForSeoLogin, String dataForSeoPassword, String openAiKey,
                                      String serpApiKey) {
        return new AppProperties(
                new AppProperties.Cors(List.of("http://localhost:5173")),
                new AppProperties.DataForSeo(dataForSeoLogin, dataForSeoPassword,
                        "https://api.dataforseo.com/v3", 1000, 2000),
                new AppProperties.SerpApi(serpApiKey, "https://serpapi.test", 1000, 2000),
                new AppProperties.OpenAi(openAiKey, "gpt-4o-mini", "https://api.openai.com/v1", 1000, 2000),
                new AppProperties.PageSpeed("", "https://example.invalid/pagespeed", 1000, 2000),
                new AppProperties.Audit(1000, 2000, 1000, 3, 1_048_576, 2),
                new AppProperties.Cache(1000, 1000, 1000),
                new AppProperties.Keyword(100, 60, 600_000),
                new AppProperties.Provider(2, 0, 3, 60_000, 0),
                new AppProperties.Scheduler(false, 900_000, 25, 60_000),
                new AppProperties.Domain(60, 86_400_000),
                new AppProperties.RateLimit(true, 65_536));
    }
}
