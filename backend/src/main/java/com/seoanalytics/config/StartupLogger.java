package com.seoanalytics.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Logs the effective startup configuration once. Credentials are never logged —
 * only whether a provider is configured.
 */
@Component
public class StartupLogger implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(StartupLogger.class);
    private static final String CREDENTIAL_PATTERN = "(?i)(password|user|pwd)=[^&;\\s]*";

    private final AppProperties properties;
    private final String datasourceUrl;

    public StartupLogger(AppProperties properties,
            @Value("${spring.datasource.url:}") String datasourceUrl) {
        this.properties = properties;
        this.datasourceUrl = datasourceUrl;
    }

    @Override
    public void run(ApplicationArguments args) {
        log.info("startup openAiConfigured={} dataForSeoConfigured={} serpApiConfigured={} pageSpeedConfigured={} "
                        + "datasource={} allowedOrigins={}",
                properties.openAiConfigured(),
                properties.dataForSeoConfigured(),
                properties.serpApiConfigured(),
                properties.pageSpeedConfigured(),
                sanitize(datasourceUrl),
                String.join(",", properties.allowedOriginsArray()));
        log.info("startup openAiModel={} (estimated domain metrics only; never used for ranks; never logged with the key)",
                properties.openai() == null ? "" : properties.openai().model());
        log.info("startup serpApiBaseUrl={} (measured Google organic rank provider; key never logged)",
                properties.serpapi() == null ? "" : properties.serpapi().baseUrl());
        log.info("startup rateLimit enabled={} maxBodyBytes={} defaultDepth={}",
                properties.rateLimit().enabled(),
                properties.rateLimit().maxBodyBytes(),
                properties.keyword().defaultDepth());
        log.info("startup cacheTtl serpSeconds={} backlinkSeconds={} pagespeedSeconds={}",
                properties.cache().serpSeconds(),
                properties.cache().backlinkSeconds(),
                properties.cache().pagespeedSeconds());
    }

    private static String sanitize(String url) {
        if (url == null) {
            return "";
        }
        return url.replaceAll(CREDENTIAL_PATTERN, "$1=***");
    }
}
