package com.seoanalytics.service;

import com.seoanalytics.client.ProviderData;
import com.seoanalytics.dto.ReaAnalytics;
import com.seoanalytics.dto.ReaLocationGrade;
import com.seoanalytics.dto.ReaValuation;
import com.seoanalytics.dto.SecurityScanResponse;
import com.seoanalytics.entity.DomainMetricSnapshotEntity;
import com.seoanalytics.repository.DomainMetricSnapshotRepository;
import com.seoanalytics.seo.PageFetcher;
import com.seoanalytics.util.Domains;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Attribute;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Static security rules and REA analytics.
 *
 * <p>The security engine evaluates response headers and raw HTML with a deterministic,
 * Semgrep-inspired rule set. It does not invoke Semgrep, execute JavaScript, inspect a
 * source repository or send exploit payloads. Findings therefore describe observable
 * hardening gaps, not proof of exploitability.</p>
 *
 * <p>REA valuation is a transparent model estimate derived from provider authority
 * metrics. Location grades describe on-page local/real-estate evidence only; neither
 * value is a financial appraisal or market report.</p>
 */
@Service
public class SecurityReaIntegrationService {

    private static final Logger log = LoggerFactory.getLogger(SecurityReaIntegrationService.class);

    private static final Pattern MAX_AGE = Pattern.compile("max-age\\s*=\\s*(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final int HSTS_MIN_MAX_AGE = 15_552_000;

    private static final List<String> SECURITY_LIMITATIONS = List.of(
            "The scan evaluates response headers and raw HTML only. JavaScript execution, authenticated areas, "
                    + "source code, dependency manifests, server configuration and runtime behaviour were not tested.",
            "A missing or weak header is a hardening opportunity. It does not prove that an application is "
                    + "exploitable, and no attack payloads were sent.",
            "Content-Security-Policy evaluation checks common weak directives and frame-ancestors coverage; full "
                    + "browser policy semantics and every directive are not simulated.",
            "This Java rule set mirrors Semgrep-style static pattern matching. It does not install or invoke the "
                    + "Semgrep CLI, and it does not scan a source repository.");

    private static final List<String> REA_LIMITATIONS = List.of(
            "REA valuation is a deterministic model estimate from point-in-time domain authority inputs. It is not "
                    + "an appraisal, broker opinion, listing price or liquidity guarantee.",
            "Provider metrics are proprietary third-party measurements. Estimated inputs are labelled; measured "
                    + "inputs still change independently of traffic, revenue and brand value.",
            "The valuation range expresses input coverage and model uncertainty, not a statistically calibrated "
                    + "confidence interval.",
            "The location grade describes on-page local/real-estate evidence. It is not a market grade, property "
                    + "valuation or verification of a business listing.");

    private static final List<HeaderRule> HEADER_RULES = List.of(
            new HeaderRule("content-security-policy", "Content-Security-Policy", "high", 15,
                    "A restrictive policy that limits script, style, frame and network origins.",
                    "A05:2021 Security Misconfiguration",
                    "CSP reduces the impact of cross-site scripting and unexpected third-party resources.",
                    "Send a Content-Security-Policy header with explicit default-src, script-src, object-src and "
                            + "frame-ancestors directives.",
                    "Content-Security-Policy: default-src 'self'; script-src 'self'; object-src 'none'; "
                            + "frame-ancestors 'none'; base-uri 'self'"),
            new HeaderRule("strict-transport-security", "Strict-Transport-Security", "high", 10,
                    "max-age of at least 15552000 seconds (180 days).",
                    "A02:2021 Cryptographic Failures",
                    "HSTS tells browsers to use HTTPS for future requests and blocks protocol downgrade attacks.",
                    "Send Strict-Transport-Security on HTTPS responses after confirming every subdomain supports HTTPS.",
                    "Strict-Transport-Security: max-age=31536000; includeSubDomains"),
            new HeaderRule("x-frame-options", "X-Frame-Options", "high", 8,
                    "DENY or SAMEORIGIN, or a CSP frame-ancestors directive.",
                    "A05:2021 Security Misconfiguration",
                    "Without frame protection, the page can be embedded in a clickjacking overlay.",
                    "Use CSP frame-ancestors as the primary control and keep X-Frame-Options as a legacy fallback.",
                    "X-Frame-Options: DENY"),
            new HeaderRule("x-content-type-options", "X-Content-Type-Options", "medium", 6,
                    "nosniff.",
                    "A05:2021 Security Misconfiguration",
                    "MIME sniffing can let a browser execute content that the server intended to be inert.",
                    "Send X-Content-Type-Options: nosniff on every response.",
                    "X-Content-Type-Options: nosniff"),
            new HeaderRule("referrer-policy", "Referrer-Policy", "medium", 5,
                    "strict-origin-when-cross-origin or a stricter policy.",
                    "A01:2021 Broken Access Control",
                    "Referrer leakage can expose paths or query parameters containing sensitive identifiers.",
                    "Choose an explicit referrer policy instead of relying on browser defaults.",
                    "Referrer-Policy: strict-origin-when-cross-origin"),
            new HeaderRule("permissions-policy", "Permissions-Policy", "low", 3,
                    "Disable powerful browser features the page does not use.",
                    "A05:2021 Security Misconfiguration",
                    "Powerful APIs such as camera, microphone and geolocation widen the attack surface when unused.",
                    "Send Permissions-Policy and deny capabilities that the page does not need.",
                    "Permissions-Policy: camera=(), microphone=(), geolocation=()"),
            new HeaderRule("cross-origin-opener-policy", "Cross-Origin-Opener-Policy", "low", 3,
                    "same-origin where isolation is compatible with the application.",
                    "A05:2021 Security Misconfiguration",
                    "Cross-origin opener isolation reduces window-reference attacks and cross-origin data access.",
                    "Adopt same-origin only after validating OAuth and payment pop-up flows.",
                    "Cross-Origin-Opener-Policy: same-origin"),
            new HeaderRule("cross-origin-resource-policy", "Cross-Origin-Resource-Policy", "low", 3,
                    "same-origin or same-site for private resources.",
                    "A05:2021 Security Misconfiguration",
                    "CORP prevents other origins from embedding protected resources in some cross-origin contexts.",
                    "Set an explicit CORP value that matches where the resource is intended to be loaded.",
                    "Cross-Origin-Resource-Policy: same-origin"),
            new HeaderRule("server", "Server", "low", 2,
                    "A generic server identifier without product versions.",
                    "A05:2021 Security Misconfiguration",
                    "Detailed server banners help attackers match exploits to the deployed stack.",
                    "Suppress version and build details from the Server header at the reverse proxy.",
                    "Server: edge"),
            new HeaderRule("x-powered-by", "X-Powered-By", "low", 2,
                    "Not sent.",
                    "A05:2021 Security Misconfiguration",
                    "Framework banners disclose implementation details that are not useful to normal clients.",
                    "Disable the framework banner in production.",
                    "X-Powered-By: (remove header)"));

    private final PageFetcher pageFetcher;
    private final DomainMetricSnapshotRepository snapshotRepository;

    public SecurityReaIntegrationService(PageFetcher pageFetcher,
                                         DomainMetricSnapshotRepository snapshotRepository) {
        this.pageFetcher = pageFetcher;
        this.snapshotRepository = snapshotRepository;
    }

    /* --------------------------------------------------------------------- */
    /* Security scan                                                          */
    /* --------------------------------------------------------------------- */

    public SecurityScanResponse scanSecurity(String url) {
        PageFetcher.FetchedPage page = pageFetcher.fetch(url);
        Instant checkedAt = Instant.now();
        List<SecurityScanResponse.HeaderCheck> headers = new ArrayList<>();
        List<SecurityScanResponse.Finding> findings = new ArrayList<>();
        int deduction = 0;

        for (HeaderRule rule : HEADER_RULES) {
            deduction += evaluateHeader(rule, page, headers, findings);
        }
        deduction += evaluateCookies(page, headers, findings);
        deduction += evaluateHtml(page, findings);

        int score = Math.max(0, Math.min(100, 100 - deduction));
        int passed = (int) headers.stream().filter(check -> "present".equals(check.status())).count();
        int critical = countSeverity(findings, "critical");
        int high = countSeverity(findings, "high");
        int medium = countSeverity(findings, "medium");
        int low = countSeverity(findings, "low");

        return new SecurityScanResponse(
                page.requestedUrl(),
                page.finalUrl(),
                checkedAt,
                score,
                grade(score),
                new SecurityScanResponse.Summary(critical, high, medium, low, passed,
                        findings.size() + passed),
                new SecurityScanResponse.Engine(
                        "SiteLens Semgrep Ruleset",
                        "static-html+headers",
                        HEADER_RULES.size() + 11,
                        "Semgrep-inspired deterministic rules over fetched HTML and response headers. "
                                + "No Semgrep process, source repository or attack payload is used."),
                headers,
                findings,
                SECURITY_LIMITATIONS);
    }

    private int evaluateHeader(HeaderRule rule, PageFetcher.FetchedPage page,
                               List<SecurityScanResponse.HeaderCheck> checks,
                               List<SecurityScanResponse.Finding> findings) {
        String value = header(page.headers(), rule.key());
        String status = value == null ? "missing" : "present";
        String severity = rule.severity();
        String why = rule.why();
        String actual = value;

        if ("strict-transport-security".equals(rule.key()) && !isHttps(page.finalUrl())) {
            checks.add(check(rule, "not-applicable", "Only applies to HTTPS responses", rule.severity()));
            return 0;
        }
        if ("strict-transport-security".equals(rule.key()) && value != null) {
            Matcher matcher = MAX_AGE.matcher(value);
            if (matcher.find()) {
                long maxAge = Long.parseLong(matcher.group(1));
                if (maxAge < HSTS_MIN_MAX_AGE) {
                    status = "weak";
                    severity = "medium";
                    why = why + " The current max-age is shorter than 180 days.";
                }
            } else {
                status = "weak";
                severity = "medium";
                why = why + " The header does not declare a usable max-age.";
            }
        }
        if ("content-security-policy".equals(rule.key()) && value != null) {
            String lower = value.toLowerCase(Locale.ROOT);
            if (lower.contains("unsafe-inline") || lower.contains("unsafe-eval")) {
                status = "weak";
                severity = "medium";
                why = why + " The policy contains unsafe-inline or unsafe-eval.";
            }
        }
        if ("referrer-policy".equals(rule.key()) && value != null
                && value.toLowerCase(Locale.ROOT).contains("unsafe-url")) {
            status = "weak";
            severity = "medium";
            why = why + " unsafe-url sends full URLs to cross-origin destinations.";
        }
        if ("x-frame-options".equals(rule.key()) && value == null) {
            String csp = header(page.headers(), "content-security-policy");
            if (csp != null && csp.toLowerCase(Locale.ROOT).contains("frame-ancestors")) {
                status = "present";
                actual = "Covered by Content-Security-Policy frame-ancestors";
            }
        }
        if (("server".equals(rule.key()) || "x-powered-by".equals(rule.key())) && value == null) {
            checks.add(check(rule, "not-applicable", "No technology banner", rule.severity()));
            return 0;
        }
        if (("server".equals(rule.key()) || "x-powered-by".equals(rule.key())) && value != null) {
            status = "weak";
            severity = "low";
            why = "The response discloses server or framework details.";
        }

        checks.add(check(rule, status, actual, severity));
        if ("present".equals(status)) {
            return 0;
        }
        findings.add(new SecurityScanResponse.Finding(
                "SEC-HEADER-" + rule.key().toUpperCase(Locale.ROOT).replace('-', '_'),
                rule.label(),
                severity,
                rule.owasp(),
                "headers",
                value == null ? "Response header not present." : "Observed value: " + value,
                rule.recommendation(),
                rule.snippet()));
        return rule.weight();
    }

    private int evaluateCookies(PageFetcher.FetchedPage page,
                                List<SecurityScanResponse.HeaderCheck> checks,
                                List<SecurityScanResponse.Finding> findings) {
        String cookies = header(page.headers(), "set-cookie");
        HeaderRule rule = new HeaderRule("set-cookie", "Set-Cookie", "high", 8,
                "Secure, HttpOnly and SameSite on every session cookie.",
                "A05:2021 Security Misconfiguration",
                "Session cookies without flags are exposed to interception or client-side script access.",
                "Set Secure, HttpOnly and an explicit SameSite value on session cookies.",
                "Set-Cookie: session=<opaque>; Secure; HttpOnly; SameSite=Lax; Path=/");
        if (cookies == null) {
            checks.add(check(rule, "not-applicable", "No Set-Cookie header observed", "info"));
            return 0;
        }

        String lower = cookies.toLowerCase(Locale.ROOT);
        List<String> missing = new ArrayList<>();
        if (!lower.contains("httponly")) {
            missing.add("HttpOnly");
        }
        if (isHttps(page.finalUrl()) && !lower.contains("secure")) {
            missing.add("Secure");
        }
        if (!lower.contains("samesite")) {
            missing.add("SameSite");
        }
        if (missing.isEmpty()) {
            checks.add(check(rule, "present", "Session flags observed", "info"));
            return 0;
        }
        checks.add(check(rule, "weak", "Missing: " + String.join(", ", missing), "high"));
        findings.add(new SecurityScanResponse.Finding(
                "SEC-HEADER-SET_COOKIE_FLAGS",
                "Cookie security flags",
                "high",
                rule.owasp(),
                "headers",
                "Set-Cookie is missing: " + String.join(", ", missing) + ". Observed value: " + cookies,
                rule.recommendation(),
                rule.snippet()));
        return rule.weight();
    }

    private int evaluateHtml(PageFetcher.FetchedPage page, List<SecurityScanResponse.Finding> findings) {
        Document document;
        try {
            document = Jsoup.parse(decode(page), page.finalUrl());
        } catch (RuntimeException e) {
            log.debug("Security HTML parse failed url={}", page.finalUrl(), e);
            return 0;
        }

        int deduction = 0;
        String pageHost = host(page.finalUrl());
        boolean https = isHttps(page.finalUrl());

        if (!https) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-TRANSPORT-HTTP",
                    "Page served without HTTPS",
                    "critical",
                    "A02:2021 Cryptographic Failures",
                    "transport",
                    "The final response URL uses HTTP, so credentials, cookies and page content can be modified "
                            + "or observed in transit.",
                    "Redirect all HTTP traffic to HTTPS and enable HSTS after confirming every subdomain supports TLS.",
                    "HTTP/1.1 301 Moved Permanently\nLocation: https://example.com/"));
            deduction += 20;
        }

        List<String> externalScriptsWithoutSri = new ArrayList<>();
        for (Element script : document.select("script[src]")) {
            String src = absolute(script, "src");
            if (isExternal(src, pageHost) && !script.hasAttr("integrity")) {
                externalScriptsWithoutSri.add(src);
            }
        }
        if (!externalScriptsWithoutSri.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-SCRIPT-SRI",
                    "Third-party scripts without Subresource Integrity",
                    "high",
                    "A08:2021 Software and Data Integrity Failures",
                    "html",
                    evidence(externalScriptsWithoutSri),
                    "Add integrity and crossorigin attributes to every third-party script whose bytes are stable.",
                    "<script src=\"https://cdn.example.com/lib.js\"\n"
                            + "        integrity=\"sha384-...\" crossorigin=\"anonymous\"></script>"));
            deduction += 8;
        }

        List<String> inlineHandlers = new ArrayList<>();
        for (Element element : document.getAllElements()) {
            for (Attribute attribute : element.attributes()) {
                if (attribute.getKey().toLowerCase(Locale.ROOT).startsWith("on")) {
                    inlineHandlers.add("<" + element.tagName() + " " + attribute.getKey() + ">");
                }
            }
        }
        if (!inlineHandlers.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-INLINE-EVENT-HANDLER",
                    "Inline event handlers",
                    "high",
                    "A03:2021 Injection",
                    "html",
                    evidence(inlineHandlers),
                    "Move handlers into JavaScript with addEventListener and eliminate inline handler strings.",
                    "element.addEventListener('click', handleClick);"));
            deduction += 8;
        }

        List<String> javascriptUrls = new ArrayList<>();
        for (Element element : document.select("[href], [src]")) {
            String href = element.hasAttr("href") ? element.attr("href") : element.attr("src");
            if (href != null && href.trim().toLowerCase(Locale.ROOT).startsWith("javascript:")) {
                javascriptUrls.add(element.tagName() + ": " + truncate(href));
            }
        }
        if (!javascriptUrls.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-JAVASCRIPT-URI",
                    "javascript: URLs",
                    "high",
                    "A03:2021 Injection",
                    "html",
                    evidence(javascriptUrls),
                    "Use ordinary URLs and attach behaviour with event listeners or framework bindings.",
                    "<button type=\"button\" data-action=\"open\">Open</button>"));
            deduction += 8;
        }

        if (https) {
            List<String> mixed = new ArrayList<>();
            for (Element element : document.select("[src], link[href], form[action]")) {
                String attribute = element.hasAttr("src") ? "src" : element.hasAttr("href") ? "href" : "action";
                String value = element.attr(attribute).trim();
                if (value.toLowerCase(Locale.ROOT).startsWith("http://")) {
                    mixed.add("<" + element.tagName() + " " + attribute + "=\"" + truncate(value) + "\">");
                }
            }
            if (!mixed.isEmpty()) {
                findings.add(new SecurityScanResponse.Finding(
                        "SEC-HTML-MIXED-CONTENT",
                        "Mixed HTTP content on an HTTPS page",
                        "high",
                        "A02:2021 Cryptographic Failures",
                        "html",
                        evidence(mixed),
                        "Serve every script, style, image, frame and form target over HTTPS.",
                        "<script src=\"https://cdn.example.com/app.js\"></script>"));
                deduction += 8;
            }
        }

        List<String> unsafeBlankLinks = new ArrayList<>();
        for (Element link : document.select("a[target=_blank]")) {
            String rel = link.attr("rel").toLowerCase(Locale.ROOT);
            if (!rel.contains("noopener") && !rel.contains("noreferrer")) {
                unsafeBlankLinks.add(truncate(link.attr("href")));
            }
        }
        if (!unsafeBlankLinks.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-TARGET-BLANK",
                    "target=_blank without noopener",
                    "medium",
                    "A05:2021 Security Misconfiguration",
                    "html",
                    evidence(unsafeBlankLinks),
                    "Add rel=\"noopener noreferrer\" to links that open a new browsing context.",
                    "<a href=\"https://example.com\" target=\"_blank\" rel=\"noopener noreferrer\">Example</a>"));
            deduction += 4;
        }

        boolean hasPasswordField = !document.select("input[type=password]").isEmpty();
        if (hasPasswordField && !https) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-PASSWORD-OVER-HTTP",
                    "Password field on an HTTP page",
                    "critical",
                    "A07:2021 Identification and Authentication Failures",
                    "html",
                    "A password input is present on a page delivered over HTTP.",
                    "Serve authentication pages only over HTTPS and redirect any HTTP request before collecting credentials.",
                    "if (!request.isSecure()) { response.sendRedirect(\"https://\" + host + request.getRequestURI()); }"));
            deduction += 15;
        }

        List<String> insecureForms = new ArrayList<>();
        for (Element form : document.select("form")) {
            String action = form.attr("action").trim();
            boolean passwordForm = !form.select("input[type=password]").isEmpty();
            boolean insecureAction = action.toLowerCase(Locale.ROOT).startsWith("http://");
            boolean passwordGet = passwordForm && "get".equalsIgnoreCase(form.attr("method"));
            if (insecureAction || passwordGet) {
                insecureForms.add(truncate(action.isBlank() ? "(current URL)" : action));
            }
        }
        if (!insecureForms.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-INSECURE-FORM",
                    "Insecure form submission",
                    "high",
                    "A02:2021 Cryptographic Failures",
                    "html",
                    evidence(insecureForms),
                    "Submit sensitive forms to an HTTPS action with method=\"post\" and a server-side CSRF defence.",
                    "<form action=\"https://example.com/login\" method=\"post\">"));
            deduction += 6;
        }

        List<String> metaRefresh = new ArrayList<>();
        for (Element meta : document.select("meta[http-equiv]")) {
            if ("refresh".equalsIgnoreCase(meta.attr("http-equiv"))) {
                String content = meta.attr("content");
                if (content.toLowerCase(Locale.ROOT).contains("url=")) {
                    metaRefresh.add(truncate(content));
                }
            }
        }
        if (!metaRefresh.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-META-REFRESH",
                    "Meta refresh navigation",
                    "medium",
                    "A05:2021 Security Misconfiguration",
                    "html",
                    evidence(metaRefresh),
                    "Use an HTTP 3xx redirect or client-side navigation instead of meta refresh.",
                    "HTTP/1.1 302 Found\nLocation: /new-path"));
            deduction += 3;
        }

        List<String> unsandboxedFrames = new ArrayList<>();
        for (Element frame : document.select("iframe[src]")) {
            String src = absolute(frame, "src");
            if (isExternal(src, pageHost) && !frame.hasAttr("sandbox")) {
                unsandboxedFrames.add(truncate(src));
            }
        }
        if (!unsandboxedFrames.isEmpty()) {
            findings.add(new SecurityScanResponse.Finding(
                    "SEC-HTML-IFRAME-SANDBOX",
                    "External iframe without sandbox",
                    "low",
                    "A05:2021 Security Misconfiguration",
                    "html",
                    evidence(unsandboxedFrames),
                    "Add an explicit sandbox allow-list to third-party frames and keep the embed on trusted origins.",
                    "<iframe src=\"https://trusted.example/embed\" sandbox=\"allow-scripts\"></iframe>"));
            deduction += 3;
        }

        return deduction;
    }

    /* --------------------------------------------------------------------- */
    /* REA valuation and location grade                                       */
    /* --------------------------------------------------------------------- */

    public ReaAnalytics reaForDomain(String domain, DomainMetricSnapshotEntity snapshot) {
        if (snapshot == null) {
            return new ReaAnalytics(Instant.now(), domain, null, "unavailable",
                    "No stored domain authority snapshot is available yet. Run a backlink/authority check "
                            + "to populate valuation inputs.",
                    null, "unavailable",
                    "Location grade requires the audited page markup. Run a site audit for this domain.",
                    REA_LIMITATIONS);
        }
        ReaValuation valuation = valuation(domain, snapshot.getDomainRank(), snapshot.getReferringDomains(),
                snapshot.getBacklinks(), snapshot.getProvider(), snapshot.getFetchedAt());
        return new ReaAnalytics(Instant.now(), domain, valuation,
                valuation == null ? "unavailable" : "available",
                valuation == null ? "No usable domain authority metric was stored for this domain." : null,
                null, "unavailable",
                "Location grade requires the audited page markup. Run a site audit for this domain.",
                REA_LIMITATIONS);
    }

    public ReaAnalytics reaForAudit(PageFetcher.FetchedPage page) {
        String domain = null;
        try {
            domain = Domains.normalize(page.finalUrl());
        } catch (RuntimeException e) {
            log.debug("Could not normalize audit domain url={}", page.finalUrl(), e);
        }

        Optional<DomainMetricSnapshotEntity> snapshot = Optional.empty();
        if (domain != null) {
            try {
                snapshot = snapshotRepository.findFirstByDomainOrderByRecordedAtDesc(domain);
            } catch (RuntimeException e) {
                log.warn("Could not load domain snapshot for REA valuation domain={}", domain, e);
            }
        }

        String resolvedDomain = domain;
        ReaValuation valuation = snapshot
                .map(value -> valuation(resolvedDomain, value.getDomainRank(), value.getReferringDomains(),
                        value.getBacklinks(), value.getProvider(), value.getFetchedAt()))
                .orElse(null);
        ReaLocationGrade location = locationGrade(page);
        String valuationReason = valuation != null ? null
                : snapshot.isPresent()
                        ? "No usable domain authority metric was stored for "
                                + (domain == null ? "this URL" : domain) + "."
                        : "No stored domain authority snapshot is available for "
                                + (domain == null ? "this URL" : domain)
                                + ". Run a backlink/authority check to populate valuation inputs.";
        return new ReaAnalytics(Instant.now(), domain, valuation,
                valuation == null ? "unavailable" : "available",
                valuationReason,
                location, location == null ? "unavailable" : "available",
                location == null ? "The fetched page had no parseable HTML body." : null,
                REA_LIMITATIONS);
    }

    private ReaValuation valuation(String domain, Integer domainRank, Integer referringDomains, Long backlinks,
                                   String providerKey, Instant asOf) {
        int populated = (domainRank == null ? 0 : 1) + (referringDomains == null ? 0 : 1)
                + (backlinks == null ? 0 : 1);
        if (populated == 0) {
            return null;
        }

        double authority = domainRank == null ? 0 : clamp(domainRank, 0, 100) / 100.0;
        double base = 1_200 + 65_000 * Math.pow(authority, 1.8);
        double multiplier = 1.0;
        if (referringDomains != null) {
            multiplier += 0.55 * Math.log10(1 + Math.max(0, referringDomains));
        }
        if (backlinks != null) {
            multiplier += 0.35 * Math.log10(1 + Math.max(0, backlinks));
        }
        double modeledMid = Math.min(25_000_000, base * multiplier);

        boolean estimated = ProviderData.estimated(providerKey);
        String confidence;
        int confidenceScore;
        double range;
        if (estimated) {
            confidence = "low";
            confidenceScore = 35;
            range = 0.55;
        } else if (populated == 3) {
            confidence = "high";
            confidenceScore = 85;
            range = 0.32;
        } else if (populated == 2) {
            confidence = "medium";
            confidenceScore = 65;
            range = 0.42;
        } else {
            confidence = "low";
            confidenceScore = 40;
            range = 0.55;
        }

        long mid = roundMoney(modeledMid);
        long low = Math.max(100, roundMoney(mid * (1 - range)));
        long high = Math.max(low + 100, roundMoney(mid * (1 + range)));
        String source = ProviderData.sourceOf(providerKey);
        String provenance = estimated ? "Estimated inputs" : "Measured inputs";

        List<ReaValuation.Driver> drivers = List.of(
                new ReaValuation.Driver("domainRank", "Domain Rank",
                        domainRank == null ? "Unavailable" : domainRank + "/100",
                        "Authority base; 0-100 provider metric, not Moz Domain Authority."),
                new ReaValuation.Driver("referringDomains", "Referring domains",
                        formatCount(referringDomains),
                        "Independent linking-domain breadth used as a logarithmic multiplier."),
                new ReaValuation.Driver("backlinks", "Backlinks",
                        formatCountLong(backlinks),
                        "Total link volume used as a smaller logarithmic multiplier."),
                new ReaValuation.Driver("provenance", "Input provenance",
                        source == null ? "Unknown" : source,
                        provenance + " from " + (providerKey == null ? "an unknown provider" : providerKey) + "."));

        return new ReaValuation(domain, "USD", low, mid, high, confidence, confidenceScore, drivers,
                "Indicative USD range = authority base (1200 + 65000 x Domain Rank^1.8) x "
                        + "(1 + 0.55 x log10(1 + referring domains) + 0.35 x log10(1 + backlinks)), rounded "
                        + "to a coarse currency step. Missing metrics contribute nothing rather than an estimate.",
                asOf == null ? Instant.now() : asOf,
                REA_LIMITATIONS);
    }

    private ReaLocationGrade locationGrade(PageFetcher.FetchedPage page) {
        if (page.body() == null || page.body().length == 0) {
            return null;
        }
        Document document = Jsoup.parse(decode(page), page.finalUrl());
        String structured = structuredData(document);
        String pageText = localText(document);
        String host = host(page.finalUrl());

        boolean realEstateEntity = containsAny(structured,
                "realestateagent", "realestatelisting", "realestateagency");
        boolean localEntity = realEstateEntity || containsAny(structured,
                "localbusiness", "professionalservice", "place", "store", "restaurant", "medicalbusiness");
        boolean address = structured.contains("postaladdress") || structured.contains("streetaddress")
                || document.select("[itemprop=address], [itemprop=streetAddress]").size() > 0;
        boolean geo = structured.contains("latitude") || structured.contains("longitude")
                || structured.contains("\"geo\"") || document.select("[itemprop=geo]").size() > 0;
        boolean serviceArea = structured.contains("areaserved") || structured.contains("\"serves\"");
        boolean localContent = containsAny(pageText, "near me", "real estate", "realtor", "property",
                "properties", "homes for sale", "apartments", "rentals", "estate agent", "letting", "mls");
        boolean phone = structured.contains("telephone") || !document.select("a[href^=tel:]").isEmpty();
        boolean map = hasMapEmbed(document);
        boolean hours = structured.contains("openinghours")
                || document.select("[itemprop=openingHours]").size() > 0;
        boolean reviews = structured.contains("aggregaterating") || structured.contains("\"review\"")
                || document.select("[itemprop=aggregateRating]").size() > 0;
        boolean sameAs = structured.contains("sameas") || document.select("[itemprop=sameAs]").size() > 0;

        int entityScore = realEstateEntity ? 100 : localEntity ? 65 : 0;
        int addressScore = (address ? 60 : 0) + (geo ? 40 : 0);
        int serviceAreaScore = (serviceArea ? 60 : 0) + (localContent ? 40 : 0);
        int contactScore = (phone ? 50 : 0) + (map ? 30 : 0) + (hours ? 20 : 0);
        int trustScore = (reviews ? 60 : 0) + (sameAs ? 40 : 0);

        List<ReaLocationGrade.Index> indices = List.of(
                new ReaLocationGrade.Index("entity", "Local entity markup", entityScore, 30,
                        realEstateEntity ? "Real-estate entity type detected in structured data."
                                : localEntity ? "Local-business entity type detected in structured data."
                                : "No LocalBusiness, Place or RealEstateAgent entity detected."),
                new ReaLocationGrade.Index("address", "Address coverage", addressScore, 20,
                        joinEvidence(address ? "Postal address markup detected." : null,
                                geo ? "Geographic coordinates detected." : null,
                                "Missing address and geo evidence.")),
                new ReaLocationGrade.Index("serviceArea", "Service area", serviceAreaScore, 20,
                        joinEvidence(serviceArea ? "areaServed or serves field detected." : null,
                                localContent ? "Local/real-estate content terms detected." : null,
                                "No explicit service-area signal detected.")),
                new ReaLocationGrade.Index("contact", "Contact surfaces", contactScore, 15,
                        joinEvidence(phone ? "Telephone link or telephone field detected." : null,
                                map ? "Map embed or map link detected." : null,
                                hours ? "Opening-hours markup detected." : null,
                                "No phone, map or hours evidence detected.")),
                new ReaLocationGrade.Index("trust", "Listing trust", trustScore, 15,
                        joinEvidence(reviews ? "Review or aggregateRating markup detected." : null,
                                sameAs ? "sameAs profile links detected." : null,
                                "No review or sameAs profile evidence detected.")));

        int score = Math.round((entityScore * 30 + addressScore * 20 + serviceAreaScore * 20
                + contactScore * 15 + trustScore * 15) / 100.0f);
        List<String> signals = new ArrayList<>();
        if (realEstateEntity) {
            signals.add("Real-estate entity markup");
        }
        if (address) {
            signals.add("Postal address");
        }
        if (geo) {
            signals.add("Geo coordinates");
        }
        if (serviceArea) {
            signals.add("areaServed");
        }
        if (phone) {
            signals.add("Telephone");
        }
        if (map) {
            signals.add("Map embed");
        }
        if (hours) {
            signals.add("Opening hours");
        }
        if (reviews) {
            signals.add("Reviews");
        }
        if (sameAs) {
            signals.add("sameAs profiles");
        }
        if (localContent) {
            signals.add("Local content terms");
        }
        if (signals.isEmpty()) {
            signals.add("No local/real-estate evidence detected on " + host);
        }

        return new ReaLocationGrade(score, grade(score), gradeLabel(score), indices, signals,
                List.of("Location grade is derived from on-page entity markup, address, service-area, contact and "
                                + "trust evidence in the fetched HTML.",
                        "It is not a market grade, property valuation or verified business listing.",
                        "Client-rendered content and third-party listing platforms were not executed or checked.",
                        "A high grade does not guarantee local rankings or lead volume."));
    }

    private static String structuredData(Document document) {
        Set<String> pieces = new LinkedHashSet<>();
        for (Element script : document.select("script[type=application/ld+json]")) {
            pieces.add(script.data().toLowerCase(Locale.ROOT));
        }
        for (Element element : document.select("[itemtype]")) {
            pieces.add(element.attr("itemtype").toLowerCase(Locale.ROOT));
        }
        for (Element element : document.select("[itemprop]")) {
            pieces.add(element.attr("itemprop").toLowerCase(Locale.ROOT));
        }
        return String.join(" ", pieces);
    }

    private static String localText(Document document) {
        StringBuilder text = new StringBuilder(document.title()).append(' ');
        text.append(document.select("h1, h2").text()).append(' ');
        if (document.body() != null) {
            text.append(document.body().text());
        }
        return text.toString().toLowerCase(Locale.ROOT);
    }

    private static boolean hasMapEmbed(Document document) {
        for (Element element : document.select("iframe[src], a[href]")) {
            String value = element.hasAttr("src") ? element.attr("src") : element.attr("href");
            String lower = value.toLowerCase(Locale.ROOT);
            if (lower.contains("google.com/maps") || lower.contains("maps.google")
                    || lower.contains("openstreetmap") || lower.contains("mapbox")) {
                return true;
            }
        }
        return false;
    }

    /* --------------------------------------------------------------------- */
    /* Shared helpers                                                         */
    /* --------------------------------------------------------------------- */

    private static int countSeverity(List<SecurityScanResponse.Finding> findings, String severity) {
        return (int) findings.stream().filter(finding -> severity.equals(finding.severity())).count();
    }

    private static String grade(int score) {
        if (score >= 90) {
            return "A";
        }
        if (score >= 80) {
            return "B";
        }
        if (score >= 70) {
            return "C";
        }
        if (score >= 60) {
            return "D";
        }
        return score >= 50 ? "E" : "F";
    }

    private static String gradeLabel(int score) {
        if (score >= 90) {
            return "Strong local footprint";
        }
        if (score >= 80) {
            return "Good local evidence";
        }
        if (score >= 70) {
            return "Moderate local evidence";
        }
        if (score >= 60) {
            return "Developing local evidence";
        }
        return score >= 50 ? "Limited local evidence" : "Minimal local evidence";
    }

    private static SecurityScanResponse.HeaderCheck check(HeaderRule rule, String status, String value,
                                                          String severity) {
        return new SecurityScanResponse.HeaderCheck(rule.key(), rule.label(), status, value, rule.expected(),
                severity, rule.owasp(), rule.why(), rule.recommendation(), rule.snippet());
    }

    private static String header(Map<String, String> headers, String key) {
        if (headers == null) {
            return null;
        }
        String value = headers.get(key);
        if (value == null) {
            for (Map.Entry<String, String> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(key)) {
                    value = entry.getValue();
                    break;
                }
            }
        }
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String decode(PageFetcher.FetchedPage page) {
        Charset charset = StandardCharsets.UTF_8;
        if (page.charset() != null && !page.charset().isBlank()) {
            try {
                charset = Charset.forName(page.charset());
            } catch (RuntimeException ignored) {
                charset = StandardCharsets.UTF_8;
            }
        }
        return new String(page.body(), charset);
    }

    private static String absolute(Element element, String attribute) {
        String value = element.absUrl(attribute);
        if (value == null || value.isBlank()) {
            value = element.attr(attribute);
        }
        return value == null ? "" : value.trim();
    }

    private static boolean isExternal(String url, String pageHost) {
        if (url == null || url.isBlank() || pageHost == null) {
            return false;
        }
        String lower = url.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        String targetHost = host(url);
        return targetHost != null && !targetHost.equalsIgnoreCase(pageHost);
    }

    private static String host(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            String host = URI.create(url).getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean isHttps(String url) {
        return url != null && url.toLowerCase(Locale.ROOT).startsWith("https://");
    }

    private static boolean containsAny(String haystack, String... needles) {
        for (String needle : needles) {
            if (haystack.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private static String evidence(List<String> values) {
        String examples = values.stream().limit(3).reduce((left, right) -> left + ", " + right).orElse("");
        return values.size() + " instance(s) detected. Examples: " + examples;
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 96 ? value : value.substring(0, 93) + "...";
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long roundMoney(double value) {
        long step = value >= 1_000_000 ? 10_000 : value >= 100_000 ? 1_000 : 100;
        return Math.max(100, Math.round(value / step) * step);
    }

    private static String formatCount(Integer value) {
        return value == null ? "Unavailable" : String.format(Locale.ROOT, "%,d", value);
    }

    private static String formatCountLong(Long value) {
        return value == null ? "Unavailable" : String.format(Locale.ROOT, "%,d", value);
    }

    private static String joinEvidence(String first, String second, String fallback) {
        if (first != null && second != null) {
            return first + " " + second;
        }
        return first != null ? first : second != null ? second : fallback;
    }

    private static String joinEvidence(String first, String second, String third, String fallback) {
        List<String> parts = new ArrayList<>();
        if (first != null) {
            parts.add(first);
        }
        if (second != null) {
            parts.add(second);
        }
        if (third != null) {
            parts.add(third);
        }
        return parts.isEmpty() ? fallback : String.join(" ", parts);
    }

    private record HeaderRule(String key, String label, String severity, int weight, String expected,
                              String owasp, String why, String recommendation, String snippet) {
    }
}
