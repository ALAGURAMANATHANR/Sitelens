package com.seoanalytics.service;

import com.seoanalytics.dto.ReaAnalytics;
import com.seoanalytics.dto.ReaLocationGrade;
import com.seoanalytics.dto.ReaValuation;
import com.seoanalytics.dto.SecurityScanResponse;
import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import com.seoanalytics.repository.DomainMetricSnapshotRepository;
import com.seoanalytics.seo.PageFetcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SecurityReaIntegrationServiceTest {

    private final PageFetcher pageFetcher = mock(PageFetcher.class);
    private final DomainMetricSnapshotRepository repository = mock(DomainMetricSnapshotRepository.class);
    private final SecurityReaIntegrationService service =
            new SecurityReaIntegrationService(pageFetcher, repository);

    @BeforeEach
    void defaultSnapshotLookup() {
        when(repository.findFirstByDomainOrderByRecordedAtDesc("example.com")).thenReturn(Optional.empty());
    }

    @Test
    void hardenedPagePassesHeaderRulesAndScoresFullMarks() {
        Map<String, String> headers = Map.of(
                "content-security-policy", "default-src 'self'; frame-ancestors 'none'",
                "strict-transport-security", "max-age=31536000; includeSubDomains",
                "x-frame-options", "DENY",
                "x-content-type-options", "nosniff",
                "referrer-policy", "strict-origin-when-cross-origin",
                "permissions-policy", "camera=(), microphone=()",
                "cross-origin-opener-policy", "same-origin",
                "cross-origin-resource-policy", "same-origin",
                "set-cookie", "session=abc; Secure; HttpOnly; SameSite=Lax");
        PageFetcher.FetchedPage page = page("https://example.com/", """
                <!doctype html><html><head><title>Acme</title></head>
                <body><h1>Acme</h1><p>Property services.</p></body></html>
                """, headers);
        when(pageFetcher.fetch("https://example.com/")).thenReturn(page);

        SecurityScanResponse response = service.scanSecurity("https://example.com/");

        assertThat(response.score()).isEqualTo(100);
        assertThat(response.grade()).isEqualTo("A");
        assertThat(response.summary().critical()).isZero();
        assertThat(response.summary().high()).isZero();
        assertThat(response.summary().passed()).isEqualTo(9);
        assertThat(response.headers()).anyMatch(header -> header.key().equals("strict-transport-security")
                && header.status().equals("present"));
        assertThat(response.engine().mode()).isEqualTo("static-html+headers");
    }

    @Test
    void insecurePageReportsTransportHeadersAndHtmlFindings() {
        PageFetcher.FetchedPage page = page("http://example.com/", """
                <!doctype html><html><head><title>Acme</title></head><body>
                <script src="https://cdn.example.com/app.js"></script>
                <a href="https://example.com/other" target="_blank">Other</a>
                <form action="http://example.com/login" method="get">
                  <input type="password" name="password" />
                </form>
                <div onclick="doThing()">Click</div>
                </body></html>
                """, Map.of());
        when(pageFetcher.fetch("http://example.com/")).thenReturn(page);

        SecurityScanResponse response = service.scanSecurity("http://example.com/");

        assertThat(response.score()).isLessThan(60);
        assertThat(response.findings()).extracting(SecurityScanResponse.Finding::ruleId)
                .contains("SEC-TRANSPORT-HTTP", "SEC-HTML-SCRIPT-SRI", "SEC-HTML-TARGET-BLANK",
                        "SEC-HTML-PASSWORD-OVER-HTTP", "SEC-HTML-INSECURE-FORM",
                        "SEC-HTML-INLINE-EVENT-HANDLER");
        assertThat(response.findings()).anyMatch(finding -> finding.ruleId().equals("SEC-TRANSPORT-HTTP")
                && finding.severity().equals("critical"));
        assertThat(response.summary().critical()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void domainValuationUsesStoredMeasuredMetricsAndLeavesLocationUnavailable() {
        DomainMetricSnapshotEntity snapshot = snapshot("dataforseo", 62, 4_500, 210_000L);
        ReaAnalytics rea = service.reaForDomain("example.com", snapshot);

        assertThat(rea.valuationStatus()).isEqualTo("available");
        assertThat(rea.valuation()).isNotNull();
        ReaValuation valuation = rea.valuation();
        assertThat(valuation.low()).isPositive();
        assertThat(valuation.mid()).isGreaterThan(valuation.low());
        assertThat(valuation.high()).isGreaterThan(valuation.mid());
        assertThat(valuation.confidence()).isEqualTo("high");
        assertThat(valuation.drivers()).anyMatch(driver -> driver.key().equals("provenance")
                && driver.value().equals("dataforseo"));
        assertThat(rea.locationStatus()).isEqualTo("unavailable");
        assertThat(rea.location()).isNull();
        assertThat(rea.locationReason()).contains("site audit");
    }

    @Test
    void missingValuationInputsStayExplicitlyUnavailable() {
        ReaAnalytics rea = service.reaForDomain("example.com", null);

        assertThat(rea.valuationStatus()).isEqualTo("unavailable");
        assertThat(rea.valuation()).isNull();
        assertThat(rea.valuationReason()).contains("backlink/authority check");
    }

    @Test
    void auditAnalyticsBuildsValuationFromLatestSnapshotAndGradesLocalEvidence() {
        when(repository.findFirstByDomainOrderByRecordedAtDesc("example.com"))
                .thenReturn(Optional.of(snapshot("openai", 58, 900, 25_000L)));
        PageFetcher.FetchedPage page = page("https://example.com/", """
                <!doctype html><html><head><title>Acme Real Estate</title>
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "RealEstateAgent",
                  "name": "Acme Real Estate",
                  "telephone": "+1-555-0100",
                  "address": {"@type": "PostalAddress", "streetAddress": "1 Main St",
                    "addressLocality": "Springfield", "postalCode": "12345"},
                  "geo": {"@type": "GeoCoordinates", "latitude": 40.1, "longitude": -75.2},
                  "areaServed": "Springfield",
                  "openingHours": "Mo-Fr 09:00-17:00",
                  "aggregateRating": {"@type": "AggregateRating", "ratingValue": 4.8},
                  "sameAs": ["https://maps.google.com/example"]
                }
                </script></head>
                <body><h1>Homes for sale in Springfield</h1>
                <a href="tel:+15550100">Call us</a>
                <a href="https://maps.google.com/example">Map</a>
                <p>Real estate agents serving the Springfield area near me.</p>
                </body></html>
                """, Map.of());
        when(pageFetcher.fetch("https://example.com/")).thenReturn(page);

        ReaAnalytics rea = service.reaForAudit(page);

        assertThat(rea.valuationStatus()).isEqualTo("available");
        assertThat(rea.valuation().confidence()).isEqualTo("low");
        assertThat(rea.locationStatus()).isEqualTo("available");
        ReaLocationGrade location = rea.location();
        assertThat(location.score()).isEqualTo(100);
        assertThat(location.grade()).isEqualTo("A");
        assertThat(location.signals()).contains("Real-estate entity markup", "Postal address", "Map embed");
        assertThat(location.limitations()).anyMatch(limitation -> limitation.contains("not a market grade"));
    }

    @Test
    void auditAnalyticsWithUnusableSnapshotExplainsMissingMetrics() {
        when(repository.findFirstByDomainOrderByRecordedAtDesc("example.com"))
                .thenReturn(Optional.of(snapshot("dataforseo", null, null, null)));
        PageFetcher.FetchedPage page = page("https://example.com/", """
                <!doctype html><html><head><title>Acme</title></head>
                <body><h1>Property services</h1></body></html>
                """, Map.of());

        ReaAnalytics rea = service.reaForAudit(page);

        assertThat(rea.valuationStatus()).isEqualTo("unavailable");
        assertThat(rea.valuation()).isNull();
        assertThat(rea.valuationReason()).contains("No usable domain authority metric");
    }

    @Test
    void auditAnalyticsWithoutSnapshotKeepsValuationUnavailableButStillGradesPage() {
        PageFetcher.FetchedPage page = page("https://example.com/", """
                <!doctype html><html><head><title>Acme</title></head>
                <body><h1>Property services</h1></body></html>
                """, Map.of());
        when(pageFetcher.fetch("https://example.com/")).thenReturn(page);

        ReaAnalytics rea = service.reaForAudit(page);

        assertThat(rea.valuationStatus()).isEqualTo("unavailable");
        assertThat(rea.valuation()).isNull();
        assertThat(rea.locationStatus()).isEqualTo("available");
        assertThat(rea.location().score()).isGreaterThan(0);
    }

    private static PageFetcher.FetchedPage page(String url, String html, Map<String, String> headers) {
        return new PageFetcher.FetchedPage(url, url, 200, List.of(),
                html.getBytes(StandardCharsets.UTF_8), "UTF-8", "text/html; charset=UTF-8",
                headers, 12L, false);
    }

    private static DomainMetricSnapshotEntity snapshot(String provider, Integer rank, Integer referringDomains,
                                                       Long backlinks) {
        Instant now = Instant.now();
        return new DomainMetricSnapshotEntity(UUID.randomUUID(), "example.com", provider, "Domain Rank",
                rank, referringDomains, backlinks, null, now, now);
    }
}
