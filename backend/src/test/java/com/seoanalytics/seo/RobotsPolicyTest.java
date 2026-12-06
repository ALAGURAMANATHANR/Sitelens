package com.seoanalytics.seo;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RobotsPolicyTest {

    @Test
    void appliesWildcardRulesAndLongestMatch() {
        RobotsPolicy policy = RobotsPolicy.parse("""
                User-agent: *
                Disallow: /private
                Allow: /private/public
                Disallow: /*.pdf$
                """);

        assertThat(policy.evaluate("GPTBot", "/private/page").allowed()).isFalse();
        assertThat(policy.evaluate("GPTBot", "/private/public/page").allowed()).isTrue();
        assertThat(policy.evaluate("GPTBot", "/docs/guide.pdf").allowed()).isFalse();
        assertThat(policy.evaluate("GPTBot", "/docs/guide.pdf?download=1").allowed()).isTrue();
    }

    @Test
    void prefersCrawlerSpecificGroupOverWildcard() {
        RobotsPolicy policy = RobotsPolicy.parse("""
                User-agent: *
                Disallow: /

                User-agent: ClaudeBot
                Allow: /
                """);

        assertThat(policy.evaluate("ClaudeBot", "/pricing").allowed()).isTrue();
        assertThat(policy.evaluate("GPTBot", "/pricing").allowed()).isFalse();
        assertThat(policy.evaluate("ClaudeBot", "/pricing").explicit()).isTrue();
    }

    @Test
    void allowWinsTieAndEmptyDisallowAllowsEverything() {
        RobotsPolicy policy = RobotsPolicy.parse("""
                User-agent: PerplexityBot
                Disallow: /page
                Allow: /page

                User-agent: *
                Disallow:
                """);

        assertThat(policy.evaluate("PerplexityBot", "/page").allowed()).isTrue();
        assertThat(policy.evaluate("Googlebot", "/anything").allowed()).isTrue();
    }

    @Test
    void supportsMultipleAgentsInOneGroup() {
        RobotsPolicy policy = RobotsPolicy.parse("""
                User-agent: GPTBot
                User-agent: PerplexityBot
                Disallow: /ai
                """);

        assertThat(policy.evaluate("GPTBot", "/ai/page").allowed()).isFalse();
        assertThat(policy.evaluate("PerplexityBot", "/ai/page").allowed()).isFalse();
        assertThat(policy.evaluate("ClaudeBot", "/ai/page").allowed()).isTrue();
    }
}
