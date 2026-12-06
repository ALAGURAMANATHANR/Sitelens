package com.seoanalytics.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.dto.AiVisibilityResponse;
import com.seoanalytics.seo.PageFetcher;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiVisibilityServiceTest {

    private static final String HTML = """
            <!doctype html>
            <html>
              <head>
                <title>Acme Labs | Analytics for teams</title>
                <meta name="description" content="Acme Labs helps teams measure product analytics and search visibility.">
                <meta property="og:site_name" content="Acme Labs">
                <script type="application/ld+json">
                  {"@context":"https://schema.org","@type":"Organization","name":"Acme Labs"}
                </script>
              </head>
              <body>
                <h1>Acme Labs analytics</h1>
                <p>Acme Labs measures search visibility. Teams choose Acme Labs for reliable evidence.</p>
              </body>
            </html>
            """;

    @Test
    void buildsPromptBoardFromLocalEvidenceAndCrawlerPermissions() {
        PageFetcher pageFetcher = mock(PageFetcher.class);
        PageFetcher.FetchedPage page = new PageFetcher.FetchedPage(
                "https://example.com/pricing",
                "https://example.com/pricing",
                200,
                List.of(),
                HTML.getBytes(StandardCharsets.UTF_8),
                "UTF-8",
                "text/html",
                new LinkedHashMap<>(),
                12L);
        when(pageFetcher.fetch("https://example.com/pricing")).thenReturn(page);
        when(pageFetcher.fetchText("https://example.com/robots.txt")).thenReturn(
                new PageFetcher.TextResource("https://example.com/robots.txt", 200, """
                        User-agent: GPTBot
                        Disallow: /private

                        User-agent: ClaudeBot
                        Disallow: /
                        """, new LinkedHashMap<>(), null));

        AiVisibilityResponse response = new AiVisibilityService(pageFetcher, new ObjectMapper())
                .analyze("https://example.com/pricing");

        assertThat(response.finalUrl()).isEqualTo("https://example.com/pricing");
        assertThat(response.brand().name()).isEqualTo("Acme Labs");
        assertThat(response.brand().domain()).isEqualTo("example.com");
        assertThat(response.brand().source()).isEqualTo("og:site_name");
        assertThat(response.brand().mentions().title()).isEqualTo(1);
        assertThat(response.brand().mentions().description()).isEqualTo(1);
        assertThat(response.brand().mentions().h1()).isEqualTo(1);
        assertThat(response.brand().mentions().body()).isGreaterThanOrEqualTo(2);

        assertThat(response.crawlers()).hasSize(5);
        assertThat(response.crawlers()).anySatisfy(crawler -> {
            if ("GPTBot".equals(crawler.bot())) {
                assertThat(crawler.status()).isEqualTo("allowed");
                assertThat(crawler.explicit()).isTrue();
            }
        });
        assertThat(response.crawlers()).anySatisfy(crawler -> {
            if ("ClaudeBot".equals(crawler.bot())) {
                assertThat(crawler.status()).isEqualTo("blocked");
                assertThat(crawler.explicit()).isTrue();
            }
        });

        assertThat(response.prompts()).hasSize(4);
        assertThat(response.prompts()).allSatisfy(prompt -> {
            assertThat(prompt.citations()).isEmpty();
            assertThat(prompt.sourceSignals()).isNotEmpty();
        });
        assertThat(response.measurement().status()).isEqualTo("unavailable");
        assertThat(response.measurement().engines()).hasSize(4)
                .allMatch(engine -> "not-configured".equals(engine.status()));
        assertThat(response.readinessScore()).isBetween(1, 100);
    }
}
