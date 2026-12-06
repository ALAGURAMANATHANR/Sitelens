package com.seoanalytics.seo;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AiCrawlerAccessCatalogTest {

    private static PageFetcher.TextResource robots(int status, String body) {
        return new PageFetcher.TextResource("https://example.com/robots.txt", status, body,
                new LinkedHashMap<>(), null);
    }

    @Test
    void reportsBlockedAllowedAndInheritedAccessForTheAuditedPath() {
        var crawlers = AiCrawlerAccessCatalog.evaluate(robots(200, """
                User-agent: GPTBot
                Disallow: /private

                User-agent: ClaudeBot
                Disallow: /
                """), "https://example.com/private/pricing");

        Map<String, AiCrawlerAccessCatalog.CrawlerAccess> byBot = new LinkedHashMap<>();
        crawlers.forEach(crawler -> byBot.put(crawler.bot(), crawler));

        assertThat(byBot.get("GPTBot").status()).isEqualTo(AiCrawlerAccessCatalog.STATUS_BLOCKED);
        assertThat(byBot.get("GPTBot").explicit()).isTrue();
        assertThat(byBot.get("ClaudeBot").status()).isEqualTo(AiCrawlerAccessCatalog.STATUS_BLOCKED);
        assertThat(byBot.get("ClaudeBot").explicit()).isTrue();
        assertThat(byBot.get("PerplexityBot").status()).isEqualTo(AiCrawlerAccessCatalog.STATUS_ALLOWED);
        assertThat(byBot.get("PerplexityBot").explicit()).isFalse();
    }

    @Test
    void treatsMissingRobotsAsNoBlockingRuleButServerErrorsAsUnavailable() {
        var missing = AiCrawlerAccessCatalog.evaluate(robots(404, ""), "https://example.com/");
        var failed = AiCrawlerAccessCatalog.evaluate(robots(500, ""), "https://example.com/");

        assertThat(missing).allMatch(crawler -> "allowed".equals(crawler.status()));
        assertThat(failed).allMatch(crawler -> "unavailable".equals(crawler.status()));
    }

    @Test
    void keepsUnknownWhenRobotsCouldNotBeFetched() {
        var crawlers = AiCrawlerAccessCatalog.evaluate(null, "https://example.com/");
        assertThat(crawlers).hasSize(5);
        assertThat(crawlers).allMatch(crawler -> "unavailable".equals(crawler.status()));
    }
}
