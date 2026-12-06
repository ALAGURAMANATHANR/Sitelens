package com.seoanalytics.seo;

import com.seoanalytics.config.AppProperties;
import com.seoanalytics.testsupport.TestProperties;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeoAnalyzerTest {

    private final AppProperties properties = TestProperties.defaults();
    private final PageFetcher pageFetcher = mock(PageFetcher.class);
    private final SeoAnalyzer analyzer = new SeoAnalyzer(pageFetcher, properties);

    private SeoAnalyzerTest() {
        when(pageFetcher.checkLink(any(), anyString()))
                .thenReturn(new PageFetcher.LinkCheckResult("link", null, "unreachable"));
    }

    private static final String GOOD_PAGE = """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8">
              <title>A well optimised example page for testing search behaviour</title>
              <meta name="description" content="This is a well written meta description that is long enough to fall inside the recommended range for search results.">
              <meta name="viewport" content="width=device-width, initial-scale=1">
              <link rel="canonical" href="https://example.com/page">
              <meta property="og:title" content="Example">
              <meta property="og:description" content="Example description">
              <meta property="og:image" content="https://example.com/image.png">
              <meta name="twitter:card" content="summary_large_image">
              <script type="application/ld+json">{"@type":"Article","name":"Example"}</script>
            </head>
            <body>
              <h1>Main heading</h1>
              <h2>Section one</h2>
              <h3>Subsection</h3>
              <p>%s</p>
              <img src="/a.png" alt="first image">
              <img src="/b.png" alt="second image">
              <a href="https://example.com/other">Internal</a>
              <a href="https://external.example.org/">External</a>
            </body>
            </html>
            """.formatted("lorem ipsum ".repeat(320));

    private static final String BAD_PAGE = """
            <html>
            <head></head>
            <body>
              <img src="/a.png">
              <img src="/b.png">
              <div>short</div>
            </body>
            </html>
            """;

    private SeoAnalyzer.AnalysisResult analyze(String html) {
        byte[] body = html.getBytes(StandardCharsets.UTF_8);
        PageFetcher.FetchedPage page = new PageFetcher.FetchedPage(
                "https://example.com/page", "https://example.com/page", 200, List.of(),
                body, "UTF-8", "text/html; charset=utf-8", null, 150L);
        return analyzer.analyze(page);
    }

    @Test
    void goodPageHasNoCriticalFindingsInStaticAnalysis() {
        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        List<SeoFinding> critical = result.findings().stream()
                .filter(f -> f.severity() == Severity.CRITICAL)
                .toList();
        assertThat(critical).isEmpty();
        assertThat(result.title()).contains("well optimised");
        assertThat(result.technical().imagesTotal()).isEqualTo(2);
        assertThat(result.technical().imagesWithAlt()).isEqualTo(2);
        assertThat(result.technical().internalLinks()).isEqualTo(1);
        assertThat(result.technical().externalLinks()).isEqualTo(1);
    }

    @Test
    void badPageReportsExpectedCriticalIssues() {
        SeoAnalyzer.AnalysisResult result = analyze(BAD_PAGE);
        List<String> criticalIds = result.findings().stream()
                .filter(f -> f.severity() == Severity.CRITICAL)
                .map(SeoFinding::id)
                .toList();
        assertThat(criticalIds).contains("title-present", "meta-description", "h1-present");
    }

    @Test
    void detectsStructuredDataAndOpenGraph() {
        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        SeoFinding structuredData = result.findings().stream()
                .filter(f -> f.id().equals("structured-data")).findFirst().orElseThrow();
        assertThat(structuredData.severity()).isEqualTo(Severity.PASSED);
        assertThat(structuredData.message()).contains("Article");

        SeoFinding openGraph = result.findings().stream()
                .filter(f -> f.id().equals("open-graph")).findFirst().orElseThrow();
        assertThat(openGraph.severity()).isEqualTo(Severity.PASSED);
    }

    @Test
    void renderedDomCheckIsNeverReportedAsVerified() {
        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        SeoFinding rendered = result.findings().stream()
                .filter(f -> f.id().equals("rendered-dom")).findFirst().orElseThrow();
        assertThat(rendered.severity()).isEqualTo(Severity.INFO);
        assertThat(rendered.requires()).isEqualTo(SeoFinding.REQUIRES_RENDERING);
    }

    @Test
    void unreachableLinksAreNotReportedAsBroken() {
        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        SeoFinding brokenLinks = result.findings().stream()
                .filter(f -> f.id().equals("broken-links")).findFirst().orElseThrow();
        assertThat(brokenLinks.severity()).isEqualTo(Severity.PASSED);
        assertThat(result.technical().brokenLinks()).isZero();
    }

    @Test
    void noIndexRobotsMetaIsCritical() {
        String html = GOOD_PAGE.replace("<meta charset=\"utf-8\">", "<meta charset=\"utf-8\"><meta name=\"robots\" content=\"noindex, nofollow\">");
        SeoAnalyzer.AnalysisResult result = analyze(html);
        SeoFinding robots = result.findings().stream()
                .filter(f -> f.id().equals("robots-meta")).findFirst().orElseThrow();
        assertThat(robots.severity()).isEqualTo(Severity.CRITICAL);
    }

    @Test
    void expandedCatalogHasAtLeast140UniqueChecks() {
        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        Set<String> ids = result.findings().stream().map(SeoFinding::id).collect(Collectors.toSet());
        assertThat(ids).hasSizeGreaterThanOrEqualTo(140);
        assertThat(ids).hasSameSizeAs(result.findings());
    }

    @Test
    void declaredSitemapReturning404IsNotReportedAsPassed() {
        when(pageFetcher.fetchText("https://example.com/robots.txt"))
                .thenReturn(new PageFetcher.TextResource("https://example.com/robots.txt", 200,
                        "User-agent: *\nSitemap: https://example.com/sitemap.xml", Map.of(), null));
        when(pageFetcher.checkLink(anyString(), anyString()))
                .thenReturn(new PageFetcher.LinkCheckResult("https://example.com/sitemap.xml", 404, null));

        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        SeoFinding sitemap = result.findings().stream()
                .filter(f -> f.id().equals("sitemap")).findFirst().orElseThrow();
        assertThat(sitemap.severity()).isEqualTo(Severity.WARNING);
        assertThat(sitemap.actual()).isEqualTo("HTTP 404");
    }

    @Test
    void robotsDisallowBlocksTheAuditedPath() {
        when(pageFetcher.fetchText("https://example.com/robots.txt"))
                .thenReturn(new PageFetcher.TextResource("https://example.com/robots.txt", 200,
                        "User-agent: Googlebot\nDisallow: /page\n", Map.of(), null));

        SeoAnalyzer.AnalysisResult result = analyze(GOOD_PAGE);
        SeoFinding allows = result.findings().stream()
                .filter(f -> f.id().equals("robots-txt-allows")).findFirst().orElseThrow();
        assertThat(allows.severity()).isEqualTo(Severity.CRITICAL);
    }
}
