package com.seoanalytics.seo;

import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.config.AppProperties;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.stereotype.Component;

/**
 * Static HTML analyzer (Jsoup). It never executes JavaScript: every finding is derived from the
 * raw HTML and HTTP response and therefore carries the matching {@code source}/{@code requires}.
 *
 * <p>The analyzer runs a catalog of more than 140 independent checks. Every check always emits a
 * finding (pass, warning, error, notice or unavailable), which keeps the report stable when the
 * same URL is audited again and makes the site-health score auditable.</p>
 */
@Component
public class SeoAnalyzer {

    private static final int TITLE_MIN = 30;
    private static final int TITLE_MAX = 60;
    private static final int DESCRIPTION_MIN = 70;
    private static final int DESCRIPTION_MAX = 160;
    private static final int CONTENT_MIN_CHARS = 300;
    private static final int MAX_OFFENDERS = 12;
    private static final long PAGE_SIZE_WARN_BYTES = 512L * 1024L;
    private static final int LINK_COUNT_WARN = 100;
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final Pattern LOCATION = Pattern.compile("(?i)^\\s*sitemap\\s*:\\s*(\\S+)", Pattern.MULTILINE);
    private static final Pattern CRAWL_DELAY = Pattern.compile("(?i)^\\s*crawl-delay\\s*:\\s*(\\S+)", Pattern.MULTILINE);
    private static final Set<String> GENERIC_ANCHORS = Set.of(
            "click here", "read more", "learn more", "more", "here", "this", "link", "website", "go");
    private static final Set<String> DEPRECATED_TAGS = Set.of(
            "acronym", "applet", "basefont", "big", "center", "dir", "font", "frame", "frameset", "noframes",
            "strike", "tt");
    private static final Set<String> CTA_WORDS = Set.of(
            "contact", "buy", "book", "get started", "request", "subscribe", "download", "call", "quote",
            "demo", "sign up", "start");
    private static final Set<String> TRUST_WORDS = Set.of("about", "contact", "privacy", "terms", "editorial");
    private static final Set<String> THIRD_PARTY_IGNORE = Set.of(
            "www.w3.org", "schema.org", "fonts.googleapis.com", "fonts.gstatic.com", "www.google-analytics.com");

    private final PageFetcher pageFetcher;
    private final AppProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    public SeoAnalyzer(PageFetcher pageFetcher, AppProperties properties) {
        this.pageFetcher = pageFetcher;
        this.properties = properties;
    }

    /** Technical facts surfaced in the report's {@code technical} block. */
    public record LinkIssue(String url, Integer status, String reason) {
    }

    public record Technical(
            long pageSizeBytes,
            int htmlLength,
            long elapsedMs,
            int imagesTotal,
            int imagesWithAlt,
            int internalLinks,
            int externalLinks,
            int brokenLinks,
            List<LinkIssue> brokenLinkDetails) {
    }

    public record AnalysisResult(List<SeoFinding> findings, Technical technical, String title,
                                 List<AiCrawlerAccessCatalog.CrawlerAccess> aiCrawlers) {
    }

    private record FetchedLink(String url, Integer status, String reason) {
    }

    private record LinkInfo(int internal, int external, int total, List<String> internalHrefs,
                            List<String> externalHrefs, List<String> allHrefs,
                            List<FetchedLink> broken, List<FetchedLink> unreachable) {
    }

    private record StructuredDataInfo(Elements scripts, List<JsonNode> nodes, List<String> types,
                                      int invalid, List<String> invalidSnippets, boolean microdata,
                                      boolean rdf) {
    }

    private record Facts(
            PageFetcher.FetchedPage page,
            Document doc,
            Map<String, String> headers,
            String html,
            String finalUrl,
            String baseUri,
            URI finalUri,
            String origin,
            boolean https,
            String title,
            String description,
            String canonical,
            String robotsMeta,
            String xRobots,
            String htmlLang,
            String dir,
            String charsetMeta,
            String viewport,
            Elements headings,
            List<Integer> headingLevels,
            Elements images,
            Elements anchors,
            LinkInfo links,
            StructuredDataInfo structuredData,
            PageFetcher.TextResource robots,
            String sitemapUrl,
            Integer sitemapStatus,
            boolean sitemapDeclared,
            String bodyText,
            int textLength,
            int wordCount,
            double textRatio) {
    }

    public AnalysisResult analyze(PageFetcher.FetchedPage page) {
        Charset charset = charsetOf(page.charset());
        byte[] body = page.body() == null ? new byte[0] : page.body();
        String html = new String(body, charset);
        String finalUrl = page.finalUrl() == null ? "" : page.finalUrl();
        Document doc = Jsoup.parse(html, finalUrl);
        Map<String, String> headers = page.headers() == null ? Map.of() : page.headers();
        URI finalUri = uriOf(finalUrl);
        String origin = originOf(finalUri);
        String bodyText = doc.body() == null ? "" : doc.body().text().trim();
        int textLength = bodyText.length();
        int wordCount = wordCount(bodyText);
        Elements headings = doc.select("h1, h2, h3, h4, h5, h6");
        List<Integer> headingLevels = new ArrayList<>();
        for (Element heading : headings) {
            headingLevels.add(Integer.parseInt(heading.tagName().substring(1)));
        }
        Elements images = doc.select("img");
        Elements anchors = doc.select("a[href]");
        LinkInfo links = inspectLinks(anchors, finalUrl);
        StructuredDataInfo structuredData = inspectStructuredData(doc);
        PageFetcher.TextResource robots = fetchRobots(origin);
        String sitemapUrl = sitemapUrl(origin, robots);
        Integer sitemapStatus = probeSitemap(sitemapUrl);
        boolean sitemapDeclared = robots != null && robots.body() != null
                && LOCATION.matcher(robots.body()).find();
        String title = doc.title() == null ? "" : doc.title().trim();
        String description = metaContent(doc, "description");
        String canonical = canonical(doc);
        String robotsMeta = firstNonBlank(metaContent(doc, "robots"), metaContent(doc, "googlebot"));
        String xRobots = header(headers, "x-robots-tag");
        Element htmlElement = doc.selectFirst("html");
        String htmlLang = htmlElement == null ? "" : htmlElement.attr("lang").trim();
        String dir = htmlElement == null ? "" : htmlElement.attr("dir").trim();
        String charsetMeta = charsetMeta(doc);
        String viewport = metaContent(doc, "viewport");

        Facts facts = new Facts(page, doc, headers, html, finalUrl, finalUrl, finalUri, origin,
                finalUrl.toLowerCase(Locale.ROOT).startsWith("https://"), title, description, canonical,
                robotsMeta, xRobots, htmlLang, dir, charsetMeta, viewport, headings, headingLevels,
                images, anchors, links, structuredData, robots, sitemapUrl, sitemapStatus, sitemapDeclared,
                bodyText, textLength, wordCount, html.isBlank() ? 0 : (double) textLength / html.length());

        int imagesWithAlt = (int) images.stream().filter(image -> image.hasAttr("alt")).count();
        List<LinkIssue> brokenLinkDetails = links.broken().stream()
                .map(link -> new LinkIssue(link.url(), link.status(), link.reason()))
                .toList();
        Technical technical = new Technical(
                body.length,
                html.length(),
                page.elapsedMs(),
                images.size(),
                imagesWithAlt,
                links.internal(),
                links.external(),
                links.broken().size(),
                brokenLinkDetails);
        List<AiCrawlerAccessCatalog.CrawlerAccess> aiCrawlers =
                AiCrawlerAccessCatalog.evaluate(robots, finalUrl);

        List<SeoFinding> findings = new ArrayList<>();
        findings.addAll(indexabilityFindings(facts));
        findings.addAll(technicalFindings(facts));
        findings.addAll(titleFindings(facts));
        findings.addAll(metadataFindings(facts));
        findings.addAll(contentFindings(facts));
        findings.addAll(imageFindings(facts));
        findings.addAll(linkFindings(facts));
        findings.addAll(socialFindings(facts));
        findings.addAll(structuredDataFindings(facts));
        findings.addAll(performanceFindings(facts));
        findings.add(new SeoFinding("rendered-dom", SeoCategory.TECHNICAL.key(), "Rendered DOM", Severity.INFO,
                "Client-side JavaScript was not executed. Dynamically injected content and attributes are not verified.",
                null, null, null, SeoFinding.SOURCE_STATIC_HTML, SeoFinding.REQUIRES_RENDERING, 1,
                "Some content may only exist after JavaScript runs, so this static audit cannot confirm it.",
                List.of()));
        return new AnalysisResult(List.copyOf(findings), technical, title, aiCrawlers);
    }

    /* ------------------------------------------------------------------ */
    /* Crawlability & indexability                                         */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> indexabilityFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        int status = f.page().status();
        String actualStatus = String.valueOf(status);
        if (status >= 200 && status < 300) {
            out.add(sf("http-status", SeoCategory.TECHNICAL, "HTTP status", Severity.PASSED,
                    "The page responded with HTTP " + status + ".", null, null, actualStatus, "200", 3));
        } else if (status >= 300 && status < 400) {
            out.add(sf("http-status", SeoCategory.TECHNICAL, "HTTP status", Severity.WARNING,
                    "The final response was HTTP " + status + ", so no final page was served.",
                    "Search engines need a 200 response to index the final URL reliably.",
                    "Serve the audited URL with HTTP 200 or redirect it to the final page.",
                    actualStatus, "200", 3));
        } else {
            out.add(sf("http-status", SeoCategory.TECHNICAL, "HTTP status", Severity.CRITICAL,
                    "The page responded with HTTP " + status + ".",
                    "A 4xx/5xx response prevents search engines from indexing the page.",
                    "Fix the server error so the URL returns HTTP 200.", actualStatus, "200", 3));
        }

        int hops = f.page().redirects() == null ? 0 : f.page().redirects().size();
        List<String> redirectUrls = f.page().redirects() == null ? List.of()
                : f.page().redirects().stream().map(PageFetcher.RedirectHop::to).limit(MAX_OFFENDERS).toList();
        if (hops <= 2) {
            out.add(sf("redirect-chain", SeoCategory.TECHNICAL, "Redirect chain", Severity.PASSED,
                    hops == 0 ? "No redirects were followed." : "Resolved " + hops + " redirect(s) to the final URL.",
                    null, null, String.valueOf(hops), "0–2 redirects", 2, redirectUrls));
        } else {
            out.add(sf("redirect-chain", SeoCategory.TECHNICAL, "Redirect chain", Severity.WARNING,
                    "The URL required " + hops + " redirects before the final page loaded.",
                    "Every redirect adds latency and can dilute link equity.",
                    "Reduce the redirect chain to a single hop.", String.valueOf(hops), "0–2 redirects",
                    2, redirectUrls));
        }

        if (f.page().redirectLoop()) {
            out.add(sf("redirect-loop", SeoCategory.TECHNICAL, "Redirect loop", Severity.CRITICAL,
                    "A redirect loop was detected while resolving the URL.",
                    "Browsers and crawlers cannot reach a page that redirects back to an earlier URL.",
                    "Remove the circular redirect and point the URL at one final destination.",
                    "loop", "no redirect loop", 3, redirectUrls));
        } else {
            out.add(sf("redirect-loop", SeoCategory.TECHNICAL, "Redirect loop", Severity.PASSED,
                    "No redirect loop was detected.", null, null, "0", "no redirect loop", 3));
        }

        if (f.https()) {
            out.add(sf("https-enabled", SeoCategory.TECHNICAL, "HTTPS", Severity.PASSED,
                    "The audited page is served over HTTPS.", null, null, "HTTPS", "HTTPS", 3));
            out.add(sf("ssl-certificate-valid", SeoCategory.TECHNICAL, "TLS certificate", Severity.PASSED,
                    "The HTTPS response completed with a JVM-trusted certificate and matching hostname.",
                    null, null, "trusted", "valid certificate", 3));
        } else {
            out.add(sf("https-enabled", SeoCategory.TECHNICAL, "HTTPS", Severity.WARNING,
                    "The audited page is served over plain HTTP.",
                    "HTTPS is a confirmed ranking signal and is required for secure browser features.",
                    "Redirect HTTP to HTTPS and serve the canonical URL over HTTPS.", "HTTP", "HTTPS", 3));
            out.add(sf("ssl-certificate-valid", SeoCategory.TECHNICAL, "TLS certificate", Severity.UNAVAILABLE,
                    "No TLS certificate was checked because the final URL is HTTP.",
                    "Certificate validity can only be verified for HTTPS responses.",
                    "Serve the page over HTTPS, then re-run the audit.", "not checked", "valid certificate", 3));
        }

        boolean requestedHttps = f.page().requestedUrl() != null
                && f.page().requestedUrl().toLowerCase(Locale.ROOT).startsWith("https://");
        if (requestedHttps || f.https()) {
            out.add(sf("http-to-https-redirect", SeoCategory.TECHNICAL, "HTTP to HTTPS redirect", Severity.PASSED,
                    requestedHttps ? "The page was already requested over HTTPS."
                            : "The HTTP request redirected to HTTPS.", null, null, "HTTPS", "HTTPS", 2));
        } else {
            out.add(sf("http-to-https-redirect", SeoCategory.TECHNICAL, "HTTP to HTTPS redirect", Severity.WARNING,
                    "The HTTP URL did not redirect to HTTPS.",
                    "A permanent redirect protects users and consolidates signals on the HTTPS URL.",
                    "Add a 301 redirect from HTTP to the HTTPS canonical URL.", "HTTP", "301 to HTTPS", 2));
        }

        String robots = f.robotsMeta() == null ? "" : f.robotsMeta().toLowerCase(Locale.ROOT);
        if (robots.isBlank()) {
            out.add(sf("robots-meta", SeoCategory.TECHNICAL, "Meta robots", Severity.PASSED,
                    "No meta robots directives were found; the page is indexable by default.",
                    null, null, null, "index,follow", 3));
        } else if (robots.contains("noindex") || robots.contains("none")) {
            out.add(sf("robots-meta", SeoCategory.TECHNICAL, "Meta robots", Severity.CRITICAL,
                    "The meta robots tag prevents indexing (content: \"" + f.robotsMeta() + "\").",
                    "A noindex directive explicitly removes the page from search results.",
                    "Remove noindex if the page should appear in search results.", f.robotsMeta(),
                    "index,follow", 3));
        } else if (robots.contains("nofollow")) {
            out.add(sf("robots-meta", SeoCategory.TECHNICAL, "Meta robots", Severity.WARNING,
                    "The meta robots tag prevents link following (content: \"" + f.robotsMeta() + "\").",
                    "Nofollow on the page can stop crawlers from discovering linked pages.",
                    "Remove nofollow unless it is intentional.", f.robotsMeta(), "index,follow", 3));
        } else {
            out.add(sf("robots-meta", SeoCategory.TECHNICAL, "Meta robots", Severity.PASSED,
                    "Meta robots directives: \"" + f.robotsMeta() + "\".", null, null, f.robotsMeta(),
                    "index,follow", 3));
        }

        String xRobots = f.xRobots() == null ? "" : f.xRobots().toLowerCase(Locale.ROOT);
        if (xRobots.contains("noindex")) {
            out.add(sf("x-robots-tag", SeoCategory.TECHNICAL, "X-Robots-Tag", Severity.CRITICAL,
                    "The X-Robots-Tag HTTP header contains noindex.",
                    "A noindex header removes the page from search results even when the HTML is indexable.",
                    "Remove noindex from the X-Robots-Tag response header.", f.xRobots(), "no noindex", 3));
        } else if (xRobots.contains("nofollow")) {
            out.add(sf("x-robots-tag", SeoCategory.TECHNICAL, "X-Robots-Tag", Severity.WARNING,
                    "The X-Robots-Tag HTTP header contains nofollow.",
                    "Nofollow can prevent search engines from following links on the page.",
                    "Remove nofollow unless it is intentional.", f.xRobots(), "no nofollow", 2));
        } else {
            out.add(sf("x-robots-tag", SeoCategory.TECHNICAL, "X-Robots-Tag", Severity.PASSED,
                    xRobots.isBlank() ? "No restrictive X-Robots-Tag header was returned."
                            : "X-Robots-Tag is present without restrictive directives.",
                    null, null, xRobots.isBlank() ? null : f.xRobots(), "no noindex/nofollow", 2));
        }

        boolean metaNoindex = robots.contains("noindex") || robots.contains("none");
        boolean headerNoindex = xRobots.contains("noindex");
        if (metaNoindex == headerNoindex) {
            out.add(sf("indexability-conflict", SeoCategory.TECHNICAL, "Indexability conflicts", Severity.PASSED,
                    "The HTML robots directive and the X-Robots-Tag header do not conflict.",
                    null, null, "consistent", "consistent directives", 2));
        } else {
            out.add(sf("indexability-conflict", SeoCategory.TECHNICAL, "Indexability conflicts", Severity.WARNING,
                    "The HTML robots directive and the X-Robots-Tag header disagree about indexability.",
                    "Conflicting directives make indexing behaviour hard to predict.",
                    "Use one source of truth for index/noindex directives.",
                    "meta=" + (metaNoindex ? "noindex" : "index") + ", header="
                            + (headerNoindex ? "noindex" : "index"),
                    "consistent directives", 2));
        }

        PageFetcher.TextResource robotsTxt = f.robots();
        if (robotsTxt == null || robotsTxt.status() == null) {
            out.add(sf("robots-txt", SeoCategory.TECHNICAL, "robots.txt", Severity.UNAVAILABLE,
                    "robots.txt could not be fetched: " + (robotsTxt == null ? "no response" : robotsTxt.reason()),
                    "Without robots.txt the crawler directives cannot be verified.",
                    "Expose a valid /robots.txt file over HTTPS and allow this URL.", null,
                    "HTTP 200 robots.txt", 2));
            out.add(sf("robots-txt-allows", SeoCategory.TECHNICAL, "robots.txt allows URL", Severity.UNAVAILABLE,
                    "The robots.txt allow/disallow state could not be verified.",
                    "A disallowed URL is not crawled, regardless of its on-page quality.",
                    "Make robots.txt reachable, then re-run the audit.", "not checked", "allowed", 3));
            out.add(sf("robots-txt-sitemap", SeoCategory.TECHNICAL, "robots.txt sitemap", Severity.UNAVAILABLE,
                    "The robots.txt sitemap directive could not be verified.",
                    "A sitemap declaration helps crawlers discover canonical URLs.",
                    "Add a Sitemap: line to robots.txt.", "not checked", "Sitemap directive", 1));
            out.add(sf("robots-txt-crawl-delay", SeoCategory.TECHNICAL, "robots.txt crawl-delay", Severity.UNAVAILABLE,
                    "The robots.txt crawl-delay directive could not be verified.",
                    "Crawl-delay is optional, but unexpected delays can slow discovery.",
                    "Re-run the audit when robots.txt is reachable.", "not checked", "no restrictive crawl-delay", 1));
        } else if (robotsTxt.status() == 404) {
            out.add(sf("robots-txt", SeoCategory.TECHNICAL, "robots.txt", Severity.INFO,
                    "No robots.txt file exists; crawlers therefore have no site-wide rules.",
                    "A missing robots.txt is valid, but you cannot communicate crawl rules or sitemap URLs.",
                    "Optionally add /robots.txt with a Sitemap directive.", "404", "HTTP 200 robots.txt", 2));
            out.add(sf("robots-txt-allows", SeoCategory.TECHNICAL, "robots.txt allows URL", Severity.PASSED,
                    "Without robots.txt, the URL is not blocked by a site-wide rule.", null, null,
                    "allowed", "allowed", 3));
            out.add(sf("robots-txt-sitemap", SeoCategory.TECHNICAL, "robots.txt sitemap", Severity.INFO,
                    "No robots.txt sitemap directive was found.",
                    "A sitemap directive is an efficient way to advertise canonical URLs.",
                    "Add a Sitemap: line if you publish a sitemap.", "none", "Sitemap directive", 1));
            out.add(sf("robots-txt-crawl-delay", SeoCategory.TECHNICAL, "robots.txt crawl-delay", Severity.PASSED,
                    "No crawl-delay directive is applied because robots.txt is absent.", null, null,
                    "none", "no restrictive crawl-delay", 1));
        } else if (robotsTxt.status() >= 200 && robotsTxt.status() < 300) {
            String body = robotsTxt.body() == null ? "" : robotsTxt.body();
            boolean blocked = !robotsAllows(body, pathOf(f.finalUri()));
            out.add(sf("robots-txt", SeoCategory.TECHNICAL, "robots.txt", Severity.PASSED,
                    "robots.txt was fetched successfully.", null, null, "HTTP " + robotsTxt.status(),
                    "HTTP 200 robots.txt", 2));
            if (blocked) {
                out.add(sf("robots-txt-allows", SeoCategory.TECHNICAL, "robots.txt allows URL", Severity.CRITICAL,
                        "robots.txt disallows crawling of the audited URL.",
                        "If the URL is disallowed, search engines cannot read the page content.",
                        "Add an Allow rule for this path or remove the blocking Disallow rule.",
                        "disallowed", "allowed", 3, List.of(f.finalUrl())));
            } else {
                out.add(sf("robots-txt-allows", SeoCategory.TECHNICAL, "robots.txt allows URL", Severity.PASSED,
                        "robots.txt does not block the audited URL.", null, null, "allowed", "allowed", 3));
            }
            Matcher sitemapMatcher = LOCATION.matcher(body);
            if (sitemapMatcher.find()) {
                out.add(sf("robots-txt-sitemap", SeoCategory.TECHNICAL, "robots.txt sitemap", Severity.PASSED,
                        "robots.txt declares a sitemap: " + sitemapMatcher.group(1) + ".", null, null,
                        sitemapMatcher.group(1), "Sitemap directive", 1, List.of(sitemapMatcher.group(1))));
            } else {
                out.add(sf("robots-txt-sitemap", SeoCategory.TECHNICAL, "robots.txt sitemap", Severity.INFO,
                        "robots.txt does not declare a sitemap.",
                        "A sitemap declaration helps crawlers discover canonical URLs.",
                        "Add a Sitemap: line to robots.txt.", "none", "Sitemap directive", 1));
            }
            Matcher delayMatcher = CRAWL_DELAY.matcher(body);
            if (delayMatcher.find()) {
                String delay = delayMatcher.group(1);
                boolean high = NUMBER.matcher(delay).find() && Integer.parseInt(NUMBER.matcher(delay).results()
                        .findFirst().map(match -> match.group()).orElse("0")) > 10;
                out.add(sf("robots-txt-crawl-delay", SeoCategory.TECHNICAL, "robots.txt crawl-delay",
                        high ? Severity.INFO : Severity.PASSED,
                        "robots.txt sets Crawl-delay: " + delay + ".", high
                                ? "A large crawl-delay can slow discovery of new pages on some crawlers."
                                : null,
                        high ? "Remove or lower crawl-delay if you need faster discovery." : null,
                        delay, "no restrictive crawl-delay", 1));
            } else {
                out.add(sf("robots-txt-crawl-delay", SeoCategory.TECHNICAL, "robots.txt crawl-delay", Severity.PASSED,
                        "robots.txt does not set a crawl-delay.", null, null, "none",
                        "no restrictive crawl-delay", 1));
            }
        } else {
            out.add(sf("robots-txt", SeoCategory.TECHNICAL, "robots.txt", Severity.WARNING,
                    "robots.txt returned HTTP " + robotsTxt.status() + ".",
                    "A server error or authorization challenge prevents crawler rules from being read.",
                    "Serve /robots.txt with HTTP 200 and plain text content.", "HTTP " + robotsTxt.status(),
                    "HTTP 200 robots.txt", 2));
            out.add(sf("robots-txt-allows", SeoCategory.TECHNICAL, "robots.txt allows URL", Severity.UNAVAILABLE,
                    "The robots.txt allow/disallow state could not be verified.",
                    "A disallowed URL is not crawled, regardless of its on-page quality.",
                    "Fix robots.txt and re-run the audit.", "not checked", "allowed", 3));
            out.add(sf("robots-txt-sitemap", SeoCategory.TECHNICAL, "robots.txt sitemap", Severity.UNAVAILABLE,
                    "The sitemap directive could not be verified because robots.txt failed.",
                    "A sitemap declaration helps crawlers discover canonical URLs.",
                    "Fix robots.txt and re-run the audit.", "not checked", "Sitemap directive", 1));
            out.add(sf("robots-txt-crawl-delay", SeoCategory.TECHNICAL, "robots.txt crawl-delay", Severity.UNAVAILABLE,
                    "The crawl-delay directive could not be verified because robots.txt failed.",
                    "Crawl-delay is optional; it cannot be checked without robots.txt.",
                    "Fix robots.txt and re-run the audit.", "not checked", "no restrictive crawl-delay", 1));
        }

        if (f.sitemapUrl() == null || f.sitemapUrl().isBlank()) {
            out.add(sf("sitemap", SeoCategory.TECHNICAL, "XML sitemap", Severity.UNAVAILABLE,
                    "No sitemap URL could be derived for this site.",
                    "A sitemap helps crawlers discover canonical pages efficiently.",
                    "Publish /sitemap.xml and reference it from robots.txt.", null, "HTTP 200 sitemap", 2));
        } else if (f.sitemapStatus() != null && f.sitemapStatus() >= 200 && f.sitemapStatus() < 400) {
            out.add(sf("sitemap", SeoCategory.TECHNICAL, "XML sitemap", Severity.PASSED,
                    "The XML sitemap is reachable at " + f.sitemapUrl() + ".", null, null,
                    "HTTP " + f.sitemapStatus(), "HTTP 200 sitemap", 2, List.of(f.sitemapUrl())));
        } else if (f.sitemapStatus() == null) {
            out.add(sf("sitemap", SeoCategory.TECHNICAL, "XML sitemap", Severity.UNAVAILABLE,
                    "The XML sitemap could not be checked at " + f.sitemapUrl() + "."
                            + (f.sitemapDeclared() ? " It is declared in robots.txt, but the response could not be verified."
                            : ""),
                    "A sitemap helps crawlers discover canonical pages efficiently.",
                    "Publish a reachable sitemap and declare it in robots.txt.", "not checked",
                    "HTTP 200 sitemap", 2));
        } else {
            out.add(sf("sitemap", SeoCategory.TECHNICAL, "XML sitemap", Severity.WARNING,
                    "The XML sitemap returned HTTP " + f.sitemapStatus() + ".",
                    "A broken sitemap can hide pages from crawlers and waste crawl budget.",
                    "Serve a valid sitemap at /sitemap.xml and declare it in robots.txt.",
                    "HTTP " + f.sitemapStatus(), "HTTP 200 sitemap", 2, List.of(f.sitemapUrl())));
        }

        String contentType = header(f.headers(), "content-type");
        if (contentType.toLowerCase(Locale.ROOT).contains("text/html")) {
            out.add(sf("content-type", SeoCategory.TECHNICAL, "HTML content type", Severity.PASSED,
                    "The response declares an HTML content type.", null, null, contentType, "text/html", 2));
        } else {
            out.add(sf("content-type", SeoCategory.TECHNICAL, "HTML content type", Severity.WARNING,
                    "The response does not declare a text/html content type.",
                    "A non-HTML content type can prevent search engines from parsing the page as a document.",
                    "Return Content-Type: text/html; charset=utf-8.", contentType.isBlank() ? null : contentType,
                    "text/html", 2));
        }

        Element refresh = f.doc().selectFirst("meta[http-equiv~=(?i)refresh]");
        if (refresh == null) {
            out.add(sf("meta-refresh", SeoCategory.TECHNICAL, "Meta refresh", Severity.PASSED,
                    "No meta refresh redirect was found.", null, null, null, "no meta refresh", 2));
        } else {
            String content = refresh.attr("content");
            boolean immediate = content.trim().startsWith("0");
            out.add(sf("meta-refresh", SeoCategory.TECHNICAL, "Meta refresh",
                    immediate ? Severity.WARNING : Severity.INFO,
                    "A meta refresh tag was found" + (content.isBlank() ? "." : " (content: \"" + content + "\")."),
                    "Meta refresh redirects are less reliable than HTTP 3xx redirects and can confuse crawlers.",
                    "Replace the meta refresh with a server-side 301 redirect.", content, "no meta refresh",
                    2, List.of(content)));
        }

        String finalPath = pathOf(f.finalUri());
        int urlLength = f.finalUrl().length();
        out.add(sf("url-length", SeoCategory.TECHNICAL, "URL length", urlLength <= 115 ? Severity.PASSED : Severity.INFO,
                "The final URL is " + urlLength + " characters long.", urlLength > 115
                        ? "Very long URLs are harder to share and may be truncated in some interfaces." : null,
                urlLength > 115 ? "Shorten the URL slug where possible." : null,
                String.valueOf(urlLength), "<= 115 characters", 1, List.of(f.finalUrl())));
        boolean hasQuery = f.finalUri() != null && f.finalUri().getRawQuery() != null;
        out.add(sf("url-parameters", SeoCategory.TECHNICAL, "URL parameters",
                hasQuery ? Severity.INFO : Severity.PASSED,
                hasQuery ? "The URL contains query parameters." : "The URL has no query parameters.",
                hasQuery ? "Parameter URLs can duplicate content when tracking values are not canonicalised." : null,
                hasQuery ? "Keep only meaningful parameters and canonicalise tracking variants." : null,
                hasQuery ? "query parameters" : "none", "clean canonical URL", 1, List.of(f.finalUrl())));
        boolean lowercase = f.finalUrl().equals(f.finalUrl().toLowerCase(Locale.ROOT));
        out.add(sf("url-lowercase", SeoCategory.TECHNICAL, "Lowercase URL",
                lowercase ? Severity.PASSED : Severity.INFO,
                lowercase ? "The URL path is lowercase." : "The URL contains uppercase characters.",
                lowercase ? null : "URLs are case-sensitive on most servers, which can create duplicate variants.",
                lowercase ? null : "Use lowercase, hyphen-separated URLs.", f.finalUrl(), "lowercase URL", 1,
                List.of(f.finalUrl())));
        boolean trailingSlash = finalPath.endsWith("/");
        out.add(sf("url-trailing-slash", SeoCategory.TECHNICAL, "Trailing slash consistency", Severity.PASSED,
                trailingSlash ? "The URL uses a trailing slash." : "The URL does not use a trailing slash; choose one form and use it consistently.",
                null, null, trailingSlash ? "with slash" : "without slash", "consistent canonical form", 1));
        boolean hyphens = finalPath.contains("_") || finalPath.contains(" ");
        out.add(sf("url-hyphens", SeoCategory.TECHNICAL, "Readable URL slug",
                hyphens ? Severity.INFO : Severity.PASSED,
                hyphens ? "The URL slug contains underscores or spaces." : "The URL slug uses readable separators.",
                hyphens ? "Hyphens are the recommended word separator in URLs." : null,
                hyphens ? "Replace underscores/spaces with hyphens." : null, finalPath, "hyphen-separated slug", 1,
                List.of(f.finalUrl())));

        List<String> mixed = mixedContent(f.doc(), f.finalUrl());
        if (!f.https() || mixed.isEmpty()) {
            out.add(sf("mixed-content", SeoCategory.TECHNICAL, "Mixed content", Severity.PASSED,
                    f.https() ? "No HTTP resources were found on the HTTPS page."
                            : "Mixed content cannot occur on an HTTP page.", null, null, "0", "0 insecure resources", 3));
        } else {
            out.add(sf("mixed-content", SeoCategory.TECHNICAL, "Mixed content", Severity.WARNING,
                    mixed.size() + " insecure HTTP resource(s) were found on an HTTPS page.",
                    "Browsers block or warn about mixed content, which can break layouts and interactive features.",
                    "Serve every script, stylesheet, image and iframe over HTTPS.", String.join(", ", mixed),
                    "0 insecure resources", 3, mixed));
        }

        List<String> insecureForms = new ArrayList<>();
        for (Element form : f.doc().select("form[action]")) {
            String action = form.attr("action").trim();
            if (f.https() && action.toLowerCase(Locale.ROOT).startsWith("http://")) {
                insecureForms.add(action);
            }
        }
        out.add(sf("insecure-form-action", SeoCategory.TECHNICAL, "Secure form action",
                insecureForms.isEmpty() ? Severity.PASSED : Severity.CRITICAL,
                insecureForms.isEmpty() ? "No form submits to an insecure HTTP endpoint."
                        : "A form submits to an insecure HTTP endpoint.",
                insecureForms.isEmpty() ? null
                        : "Submitting credentials or personal data over HTTP exposes them to interception.",
                insecureForms.isEmpty() ? null : "Change the form action to HTTPS.",
                insecureForms.isEmpty() ? "0 insecure forms" : String.join(", ", limit(insecureForms)),
                "HTTPS form actions", 3, insecureForms));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Technical, HTTPS and HTML structure                                 */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> technicalFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        headerCheck(out, f, "hsts", "Strict-Transport-Security", "strict-transport-security",
                Severity.WARNING, "HSTS tells browsers to use HTTPS automatically and prevents downgrade attacks.",
                "Add Strict-Transport-Security after confirming HTTPS works on every subdomain.",
                "max-age=31536000", 2);
        headerCheck(out, f, "content-security-policy", "Content-Security-Policy", "content-security-policy",
                Severity.WARNING, "A CSP reduces the impact of injected scripts and malicious third-party resources.",
                "Define a CSP that allows only the origins your page actually uses.",
                "a restrictive Content-Security-Policy", 2);
        headerCheck(out, f, "x-frame-options", "X-Frame-Options", "x-frame-options", Severity.INFO,
                "Framing protection prevents clickjacking when legacy browsers ignore CSP frame-ancestors.",
                "Set X-Frame-Options: DENY or SAMEORIGIN, or use CSP frame-ancestors.", "DENY or SAMEORIGIN", 1);
        headerCheck(out, f, "x-content-type-options", "X-Content-Type-Options", "x-content-type-options",
                Severity.WARNING, "MIME sniffing can make browsers execute content as a different type.",
                "Set X-Content-Type-Options: nosniff.", "nosniff", 1);
        headerCheck(out, f, "referrer-policy", "Referrer-Policy", "referrer-policy", Severity.INFO,
                "A referrer policy controls how much URL information is shared with other origins.",
                "Use strict-origin-when-cross-origin or a stricter policy.", "strict-origin-when-cross-origin", 1);
        headerCheck(out, f, "permissions-policy", "Permissions-Policy", "permissions-policy", Severity.INFO,
                "Permissions-Policy limits access to powerful browser features such as camera and geolocation.",
                "Disable features the page does not use.", "restrictive Permissions-Policy", 1);
        headerCheck(out, f, "cache-control", "Cache-Control", "cache-control", Severity.WARNING,
                "Explicit caching lets browsers and CDNs reuse the response and reduces repeat load time.",
                "Set a Cache-Control policy appropriate for HTML and static assets.", "explicit Cache-Control", 2);
        headerCheck(out, f, "etag", "ETag", "etag", Severity.INFO,
                "Validators such as ETag make conditional requests cheaper.",
                "Enable ETag or Last-Modified validation on the server.", "ETag", 1);
        headerCheck(out, f, "last-modified", "Last-Modified", "last-modified", Severity.INFO,
                "A Last-Modified header helps crawlers and caches decide when content changed.",
                "Return an accurate Last-Modified header.", "Last-Modified", 1);
        headerCheck(out, f, "content-encoding", "Content-Encoding", "content-encoding", Severity.WARNING,
                "Compressed HTML transfers fewer bytes and improves loading time.",
                "Enable gzip or Brotli compression for HTML responses.", "gzip or br", 2);
        headerCheck(out, f, "vary", "Vary", "vary", Severity.INFO,
                "Vary tells caches that the response changes with request headers such as Accept-Encoding.",
                "Add Vary: Accept-Encoding when compression is negotiated.", "Vary: Accept-Encoding", 1);
        headerCheck(out, f, "content-language", "Content-Language", "content-language", Severity.INFO,
                "Content-Language reinforces the page language for user agents and caches.",
                "Return a Content-Language header that matches the page language.", "the page language", 1);
        headerCheck(out, f, "server", "Server header", "server", Severity.INFO,
                "The Server header is informational and can reveal software versions.",
                "Consider removing version details from the Server header.", "generic Server header", 1);
        headerCheck(out, f, "access-control-allow-origin", "CORS policy", "access-control-allow-origin", Severity.INFO,
                "An explicit CORS policy avoids accidental cross-origin exposure.",
                "Only allow origins that need access to the resource.", "restrictive CORS policy", 1);
        headerCheck(out, f, "x-dns-prefetch-control", "DNS prefetch control", "x-dns-prefetch-control", Severity.INFO,
                "DNS prefetch control limits speculative DNS lookups triggered by links.",
                "Set X-DNS-Prefetch-Control intentionally.", "on or off intentionally", 1);
        headerCheck(out, f, "cross-origin-opener-policy", "Cross-Origin-Opener-Policy",
                "cross-origin-opener-policy", Severity.INFO,
                "COOP isolates the browsing context from cross-origin windows.",
                "Use same-origin or same-origin-allow-popups as appropriate.", "same-origin", 1);
        headerCheck(out, f, "cross-origin-resource-policy", "Cross-Origin-Resource-Policy",
                "cross-origin-resource-policy", Severity.INFO,
                "CORP controls which origins may embed the resource.",
                "Use same-origin or same-site unless cross-origin embedding is required.", "same-origin", 1);
        headerCheck(out, f, "origin-agent-cluster", "Origin-Agent-Cluster", "origin-agent-cluster", Severity.INFO,
                "Origin-Agent-Cluster opts the page into stricter origin isolation.",
                "Set Origin-Agent-Cluster: ?1 when compatible.", "?1", 1);

        String poweredBy = header(f.headers(), "x-powered-by");
        out.add(sf("x-powered-by", SeoCategory.TECHNICAL, "Technology disclosure", Severity.INFO,
                poweredBy.isBlank() ? "No X-Powered-By header was returned."
                        : "The X-Powered-By header discloses the application stack (" + poweredBy + ").",
                poweredBy.isBlank() ? "Hiding the application stack is optional."
                        : "Version or framework disclosure can help attackers target known issues.",
                poweredBy.isBlank() ? null : "Remove X-Powered-By from public responses.",
                poweredBy.isBlank() ? null : poweredBy, "no technology disclosure", 1));
        String serverTiming = header(f.headers(), "server-timing");
        out.add(sf("server-timing", SeoCategory.TECHNICAL, "Server-Timing", Severity.INFO,
                serverTiming.isBlank() ? "No Server-Timing header was returned."
                        : "Server-Timing is exposed: " + serverTiming + ".",
                serverTiming.isBlank() ? "Server-Timing is optional and useful for debugging."
                        : "Server-Timing can reveal backend component names.",
                serverTiming.isBlank() ? null : "Expose only the timing values you need.",
                serverTiming.isBlank() ? null : serverTiming, "optional timing header", 1));

        String contentType = header(f.headers(), "content-type");
        boolean charsetHeader = contentType.toLowerCase(Locale.ROOT).contains("charset=");
        out.add(sf("charset-header", SeoCategory.TECHNICAL, "Charset header",
                charsetHeader ? Severity.PASSED : Severity.WARNING,
                charsetHeader ? "The Content-Type header declares a character set."
                        : "The Content-Type header does not declare a character set.",
                charsetHeader ? null
                        : "Without a declared charset, browsers may guess the encoding and render text incorrectly.",
                charsetHeader ? null : "Return Content-Type: text/html; charset=utf-8.",
                charsetHeader ? contentType : null, "charset in Content-Type", 2));

        if (f.htmlLang().isBlank()) {
            out.add(sf("html-lang", SeoCategory.TECHNICAL, "Language attribute", Severity.WARNING,
                    "The <html> element has no lang attribute.",
                    "The lang attribute helps search engines and assistive technology understand the page language.",
                    "Add lang=\"en\" (or the page language) to the <html> element.", null,
                    "a lang attribute", 2));
        } else {
            out.add(sf("html-lang", SeoCategory.TECHNICAL, "Language attribute", Severity.PASSED,
                    "The <html> element declares lang=\"" + f.htmlLang() + "\".", null, null, f.htmlLang(),
                    "a lang attribute", 2));
        }
        boolean validLang = f.htmlLang().matches("(?i)[a-z]{2,3}(-[a-z0-9]{2,8})*");
        out.add(sf("html-lang-valid", SeoCategory.TECHNICAL, "Language code",
                validLang ? Severity.PASSED : Severity.INFO,
                validLang ? "The language code follows a BCP 47-like pattern."
                        : "The language code is missing or not a recognisable BCP 47 value.",
                validLang ? null : "An invalid language code is ignored by some crawlers and screen readers.",
                validLang ? null : "Use a valid BCP 47 language tag such as en or en-GB.",
                f.htmlLang(), "BCP 47 language tag", 1));
        boolean dirValid = f.dir().isBlank() || "ltr".equalsIgnoreCase(f.dir()) || "rtl".equalsIgnoreCase(f.dir())
                || "auto".equalsIgnoreCase(f.dir());
        out.add(sf("html-dir", SeoCategory.TECHNICAL, "Text direction",
                dirValid ? Severity.PASSED : Severity.INFO,
                f.dir().isBlank() ? "No dir attribute is declared; the browser default is used."
                        : "The html dir attribute is \"" + f.dir() + "\".",
                dirValid ? null : "An invalid dir value can produce the wrong reading direction.",
                dirValid ? null : "Use dir=\"ltr\", dir=\"rtl\" or dir=\"auto\".",
                f.dir().isBlank() ? null : f.dir(), "valid dir attribute", 1));
        boolean doctype = f.html().toLowerCase(Locale.ROOT).matches("(?s)^\\s*<!doctype\\s+html.*");
        out.add(sf("doctype", SeoCategory.TECHNICAL, "HTML doctype",
                doctype ? Severity.PASSED : Severity.WARNING,
                doctype ? "The document starts with an HTML5 doctype."
                        : "The document does not start with an HTML5 doctype.",
                doctype ? null : "Without a doctype browsers may use quirks mode, which changes rendering.",
                doctype ? null : "Start the document with <!doctype html>.",
                doctype ? "html5" : "missing", "<!doctype html>", 2));
        if (f.viewport().isBlank()) {
            out.add(sf("viewport", SeoCategory.TECHNICAL, "Viewport meta tag", Severity.WARNING,
                    "No viewport meta tag was found.",
                    "A viewport tag is required for readable mobile layouts and mobile-first indexing.",
                    "Add <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">.", null,
                    "width=device-width", 2));
        } else {
            out.add(sf("viewport", SeoCategory.TECHNICAL, "Viewport meta tag", Severity.PASSED,
                    "A viewport meta tag is present.", null, null, f.viewport(), "width=device-width", 2));
        }
        boolean widthDevice = f.viewport().toLowerCase(Locale.ROOT).contains("width=device-width");
        out.add(sf("viewport-width", SeoCategory.TECHNICAL, "Viewport width",
                widthDevice ? Severity.PASSED : Severity.WARNING,
                widthDevice ? "The viewport uses width=device-width."
                        : "The viewport does not use width=device-width.",
                widthDevice ? null : "A fixed viewport width can make the page unusable on mobile devices.",
                widthDevice ? null : "Set width=device-width in the viewport meta tag.",
                f.viewport(), "width=device-width", 2));
        boolean scalable = !f.viewport().toLowerCase(Locale.ROOT).contains("maximum-scale=1")
                && !f.viewport().toLowerCase(Locale.ROOT).contains("user-scalable=no");
        out.add(sf("viewport-max-scale", SeoCategory.TECHNICAL, "Viewport zoom",
                scalable ? Severity.PASSED : Severity.WARNING,
                scalable ? "The viewport does not disable pinch zoom."
                        : "The viewport prevents users from zooming.",
                scalable ? null : "Disabling zoom is an accessibility problem and can trigger mobile usability warnings.",
                scalable ? null : "Remove maximum-scale=1 and user-scalable=no.",
                f.viewport(), "zoom enabled", 2));
        boolean charsetEarly = !f.charsetMeta().isBlank();
        out.add(sf("meta-charset", SeoCategory.TECHNICAL, "Charset declaration",
                charsetEarly ? Severity.PASSED : Severity.WARNING,
                charsetEarly ? "The document declares charset=\"" + f.charsetMeta() + "\"."
                        : "No charset declaration was found in the document head.",
                charsetEarly ? null : "A missing charset can cause text corruption when the server charset is absent.",
                charsetEarly ? null : "Add <meta charset=\"utf-8\"> as the first head element.",
                f.charsetMeta(), "utf-8", 2));

        Elements iframes = f.doc().select("iframe");
        out.add(sf("iframe", SeoCategory.TECHNICAL, "Iframes",
                iframes.isEmpty() ? Severity.PASSED : Severity.INFO,
                iframes.isEmpty() ? "No iframes were found."
                        : iframes.size() + " iframe(s) were found. Their content is not part of this page's HTML.",
                iframes.isEmpty() ? null : "Iframe content is not indexed as part of the parent page.",
                iframes.isEmpty() ? null : "Use iframes only when necessary and give each a title.",
                String.valueOf(iframes.size()), "documented iframe usage", 1,
                iframes.stream().map(iframe -> iframe.absUrl("src")).filter(url -> !url.isBlank())
                        .limit(MAX_OFFENDERS).toList()));
        Elements objects = f.doc().select("object, embed");
        out.add(sf("object-embed", SeoCategory.TECHNICAL, "Embedded objects",
                objects.isEmpty() ? Severity.PASSED : Severity.INFO,
                objects.isEmpty() ? "No object or embed elements were found."
                        : objects.size() + " legacy object/embed element(s) were found.",
                objects.isEmpty() ? null : "Legacy embeds can be inaccessible and may not be indexed.",
                objects.isEmpty() ? null : "Prefer native HTML or a linked resource.",
                String.valueOf(objects.size()), "no legacy embeds", 1));
        List<String> deprecated = new ArrayList<>();
        for (String tag : DEPRECATED_TAGS) {
            if (!f.doc().select(tag).isEmpty()) {
                deprecated.add("<" + tag + ">");
            }
        }
        out.add(sf("deprecated-tags", SeoCategory.TECHNICAL, "Deprecated HTML",
                deprecated.isEmpty() ? Severity.PASSED : Severity.INFO,
                deprecated.isEmpty() ? "No deprecated presentational tags were found."
                        : "Deprecated tags were found: " + String.join(", ", deprecated) + ".",
                deprecated.isEmpty() ? null : "Deprecated tags are less accessible and harder to style consistently.",
                deprecated.isEmpty() ? null : "Replace them with semantic elements and CSS.",
                deprecated.isEmpty() ? null : String.join(", ", deprecated), "no deprecated tags", 1, deprecated));
        int inlineHandlers = 0;
        for (Element element : f.doc().getAllElements()) {
            for (org.jsoup.nodes.Attribute attribute : element.attributes().asList()) {
                if (attribute.getKey().toLowerCase(Locale.ROOT).startsWith("on")) {
                    inlineHandlers++;
                }
            }
        }
        out.add(sf("inline-event-handlers", SeoCategory.TECHNICAL, "Inline event handlers",
                inlineHandlers == 0 ? Severity.PASSED : Severity.INFO,
                inlineHandlers == 0 ? "No inline event handler attributes were found."
                        : inlineHandlers + " inline event handler attribute(s) were found.",
                inlineHandlers == 0 ? null : "Inline handlers make CSP adoption harder and mix behaviour with markup.",
                inlineHandlers == 0 ? null : "Move handlers into external scripts and attach events with addEventListener.",
                String.valueOf(inlineHandlers), "0 inline handlers", 1));
        boolean documentWrite = f.doc().select("script").stream()
                .anyMatch(script -> script.data().toLowerCase(Locale.ROOT).contains("document.write"));
        out.add(sf("document-write", SeoCategory.TECHNICAL, "document.write usage",
                documentWrite ? Severity.INFO : Severity.PASSED,
                documentWrite ? "A script uses document.write()."
                        : "No document.write() usage was found in inline scripts.",
                documentWrite ? "document.write() can block parsing and overwrite the document." : null,
                documentWrite ? "Render content server-side or use DOM APIs instead." : null,
                documentWrite ? "found" : "none", "no document.write", 1));
        Element base = f.doc().selectFirst("base[href]");
        out.add(sf("base-tag", SeoCategory.TECHNICAL, "Base URL tag",
                base == null ? Severity.PASSED : Severity.INFO,
                base == null ? "No <base> tag is used." : "A <base> tag changes how relative URLs are resolved.",
                base == null ? null : "A base tag can surprise authors and analytics tools by changing every relative URL.",
                base == null ? null : "Prefer absolute URLs or a root-relative URL structure.",
                base == null ? null : base.attr("href"), "no base tag", 1,
                base == null ? List.of() : List.of(base.attr("href"))));
        return out;
    }

    private void headerCheck(List<SeoFinding> out, Facts f, String id, String label, String header,
                             Severity missingSeverity, String why, String recommendation, String expected,
                             int weight) {
        String value = header(f.headers(), header);
        if (value.isBlank()) {
            out.add(sf(id, SeoCategory.TECHNICAL, label, missingSeverity,
                    "The " + header + " response header is missing.", why, recommendation, null, expected, weight));
        } else {
            out.add(sf(id, SeoCategory.TECHNICAL, label, Severity.PASSED,
                    label + " is present: " + truncate(value, 160) + ".", null, null, value, expected, weight));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Titles and headings                                                 */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> titleFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        List<String> titles = f.doc().select("title").eachText();
        String title = f.title();
        if (title.isBlank()) {
            out.add(sf("title-present", SeoCategory.TITLES, "Title tag", Severity.CRITICAL,
                    "No <title> tag was found.", "The title is the strongest on-page relevance signal and is used as the search result headline.",
                    "Add a descriptive title of 30–60 characters.", null, "A descriptive <title> element", 3));
        } else {
            out.add(sf("title-present", SeoCategory.TITLES, "Title tag", Severity.PASSED,
                    "Title: \"" + title + "\".", null, null, title, "A descriptive <title> element", 3));
        }
        int length = title.length();
        if (length >= TITLE_MIN && length <= TITLE_MAX) {
            out.add(sf("title-length", SeoCategory.TITLES, "Title tag length", Severity.PASSED,
                    "Title is " + length + " characters.", null, null, String.valueOf(length),
                    "30–60 characters", 2));
        } else {
            out.add(sf("title-length", SeoCategory.TITLES, "Title tag length", Severity.WARNING,
                    "Title is " + length + " characters; the recommended range is 30–60.",
                    "Titles that are too short waste relevance; titles that are too long are truncated in search results.",
                    length > TITLE_MAX ? "Shorten the title to 60 characters or fewer."
                            : "Lengthen the title to at least 30 characters.",
                    String.valueOf(length), "30–60 characters", 2));
        }
        int titleWords = title.isBlank() ? 0 : title.split("\\s+").length;
        out.add(sf("title-word-count", SeoCategory.TITLES, "Title word count",
                titleWords >= 4 && titleWords <= 10 ? Severity.PASSED : Severity.INFO,
                "The title contains " + titleWords + " word(s).",
                titleWords < 4 ? "Very short titles may not communicate enough context." : null,
                titleWords < 4 ? "Add meaningful terms to the title." : null,
                String.valueOf(titleWords), "4–10 words", 1, List.of(title)));
        out.add(sf("title-multiple", SeoCategory.TITLES, "Multiple title tags",
                titles.size() <= 1 ? Severity.PASSED : Severity.WARNING,
                titles.size() <= 1 ? "At most one title element was found."
                        : titles.size() + " title elements were found.",
                titles.size() <= 1 ? null : "Multiple titles make it unclear which headline search engines will use.",
                titles.size() <= 1 ? null : "Keep exactly one <title> in the document head.",
                String.valueOf(titles.size()), "exactly one title", 2, titles));
        boolean emptyTitle = !titles.isEmpty() && titles.stream().anyMatch(value -> value == null || value.isBlank());
        out.add(sf("title-empty", SeoCategory.TITLES, "Empty title tags",
                emptyTitle ? Severity.WARNING : Severity.PASSED,
                emptyTitle ? "At least one title element is empty." : "No empty title element was found.",
                emptyTitle ? "An empty title provides no relevance signal." : null,
                emptyTitle ? "Remove empty title elements and keep one descriptive title." : null,
                emptyTitle ? "empty title" : "0 empty", "no empty titles", 2));
        int titlePixels = (int) Math.round(length * 8.5);
        out.add(sf("title-pixel-width", SeoCategory.TITLES, "Title pixel width",
                titlePixels <= 600 ? Severity.PASSED : Severity.INFO,
                "The title is approximately " + titlePixels + " pixels wide.",
                titlePixels <= 600 ? null : "Long titles may be truncated in desktop search results.",
                titlePixels <= 600 ? null : "Keep the title under roughly 600 pixels (about 60 characters).",
                titlePixels + " px", "<= 600 px", 1));
        boolean truncationRisk = length > TITLE_MAX || titlePixels > 600;
        out.add(sf("title-truncation", SeoCategory.TITLES, "Title truncation risk",
                truncationRisk ? Severity.INFO : Severity.PASSED,
                truncationRisk ? "The title may be truncated in search results."
                        : "The title is within a typical search-result width.",
                truncationRisk ? "Truncated titles can hide the most important words." : null,
                truncationRisk ? "Put the primary keyword and value proposition near the start." : null,
                truncationRisk ? "risk" : "none", "no truncation", 1));
        String siteName = metaProperty(f.doc(), "og:site_name");
        String brandToken = siteName.isBlank() ? normalizedHost(f.finalUrl()) : siteName;
        boolean brandInTitle = brandToken.isBlank() || title.toLowerCase(Locale.ROOT)
                .contains(brandToken.toLowerCase(Locale.ROOT).replace("www.", ""));
        out.add(sf("title-brand", SeoCategory.TITLES, "Brand in title",
                brandInTitle ? Severity.PASSED : Severity.INFO,
                brandInTitle ? "The title includes or does not require a brand token."
                        : "The site brand does not appear in the title.",
                brandInTitle ? null : "A brand token can improve recognition in search results.",
                brandInTitle ? null : "Consider adding the brand at the end of the title.",
                title, "optional brand token", 1, List.of(title)));
        List<String> h1Texts = f.doc().select("h1").eachText();
        List<String> titleTerms = terms(title);
        List<String> h1Terms = terms(String.join(" ", h1Texts));
        long shared = titleTerms.stream().filter(h1Terms::contains).count();
        out.add(sf("title-keyword", SeoCategory.TITLES, "Title/H1 alignment",
                shared > 0 || titleTerms.isEmpty() || h1Terms.isEmpty() ? Severity.PASSED : Severity.INFO,
                shared > 0 ? "The title and H1 share " + shared + " meaningful term(s)."
                        : "The title and H1 do not share meaningful terms.",
                shared > 0 ? null : "Aligned title and H1 help search engines understand the page topic.",
                shared > 0 ? null : "Use the primary topic consistently in the title and H1.",
                shared + " shared terms", "shared topic terms", 1, List.of(title + " | " + String.join(" | ", h1Texts))));
        out.add(sf("title-duplicate-sitewide", SeoCategory.TITLES, "Duplicate titles across site",
                Severity.UNAVAILABLE,
                "Duplicate title detection across the site requires a site crawl.",
                "Repeated titles across many URLs can create keyword cannibalisation and weak relevance.",
                "Run a full-site crawl or compare titles in a sitemap-level audit.",
                "not checked", "unique title per page", 2));
        out.addAll(headingFindings(f, h1Texts));
        return out;
    }

    private List<SeoFinding> headingFindings(Facts f, List<String> h1Texts) {
        List<SeoFinding> out = new ArrayList<>();
        int h1Count = f.doc().select("h1").size();
        if (h1Count == 1) {
            out.add(sf("h1-present", SeoCategory.TITLES, "H1 heading", Severity.PASSED,
                    "Exactly one H1 heading was found.", null, null, "1", "exactly one H1", 3));
        } else if (h1Count == 0) {
            out.add(sf("h1-present", SeoCategory.TITLES, "H1 heading", Severity.CRITICAL,
                    "No H1 heading was found.", "The H1 gives the page a clear primary topic for users and crawlers.",
                    "Add a single H1 that describes the page topic.", "0", "exactly one H1", 3));
        } else {
            out.add(sf("h1-present", SeoCategory.TITLES, "H1 heading", Severity.WARNING,
                    h1Count + " H1 headings were found; exactly one is recommended.",
                    "Multiple H1s can blur the page's primary topic.",
                    "Keep a single H1 and demote the others to H2/H3.", String.valueOf(h1Count),
                    "exactly one H1", 3));
        }
        boolean emptyH1 = h1Texts.stream().anyMatch(text -> text == null || text.isBlank());
        out.add(sf("h1-empty", SeoCategory.TITLES, "H1 text",
                h1Count == 0 ? Severity.UNAVAILABLE : emptyH1 ? Severity.WARNING : Severity.PASSED,
                h1Count == 0 ? "No H1 exists, so its text cannot be checked."
                        : emptyH1 ? "An H1 heading has no visible text." : "The H1 contains visible text.",
                emptyH1 ? "An empty heading gives no topic signal." : null,
                emptyH1 ? "Add descriptive text to the H1." : null,
                emptyH1 ? "empty" : h1Texts.isEmpty() ? null : String.join(" | ", h1Texts),
                "non-empty H1", 2, h1Texts));
        int h1Length = h1Texts.isEmpty() ? 0 : h1Texts.get(0).length();
        out.add(sf("h1-length", SeoCategory.TITLES, "H1 length",
                h1Count == 0 ? Severity.UNAVAILABLE : h1Length <= 70 ? Severity.PASSED : Severity.INFO,
                h1Count == 0 ? "No H1 exists, so its length cannot be checked."
                        : "The first H1 is " + h1Length + " characters long.",
                h1Length > 70 ? "Very long H1s are hard to scan and may wrap awkwardly." : null,
                h1Length > 70 ? "Shorten the H1 to a concise topic statement." : null,
                String.valueOf(h1Length), "<= 70 characters", 1));
        out.add(sf("h1-multiple", SeoCategory.TITLES, "Multiple H1 check",
                h1Count > 1 ? Severity.WARNING : Severity.PASSED,
                h1Count > 1 ? "More than one H1 was found." : "The page does not contain multiple H1s.",
                h1Count > 1 ? "Competing H1s can dilute topical focus." : null,
                h1Count > 1 ? "Use one H1 and structure the rest as H2/H3." : null,
                String.valueOf(h1Count), "0–1", 2));
        List<String> titleTerms = terms(f.title());
        List<String> h1Terms = terms(String.join(" ", h1Texts));
        long shared = h1Terms.stream().filter(titleTerms::contains).count();
        out.add(sf("h1-keyword", SeoCategory.TITLES, "H1 topic alignment",
                shared > 0 || h1Terms.isEmpty() || titleTerms.isEmpty() ? Severity.PASSED : Severity.INFO,
                shared > 0 ? "The H1 shares " + shared + " meaningful term(s) with the title."
                        : "The H1 and title do not share meaningful terms.",
                shared > 0 ? null : "Aligned headings reinforce the page topic.",
                shared > 0 ? null : "Use the primary topic consistently in the title and H1.",
                shared + " shared terms", "shared topic terms", 1));
        int h2Count = f.doc().select("h2").size();
        if (h2Count > 0) {
            out.add(sf("h2-present", SeoCategory.TITLES, "H2 headings", Severity.PASSED,
                    h2Count + " H2 heading(s) were found.", null, null, String.valueOf(h2Count),
                    "at least one H2", 2));
        } else {
            out.add(sf("h2-present", SeoCategory.TITLES, "H2 headings", Severity.WARNING,
                    "No H2 headings were found.", "H2s break content into scannable sections and clarify subtopics.",
                    "Structure the content with H2 subheadings.", "0", "at least one H2", 2));
        }
        out.add(sf("h2-count", SeoCategory.TITLES, "H2 section count",
                h2Count >= 2 ? Severity.PASSED : Severity.INFO,
                "The page contains " + h2Count + " H2 heading(s).",
                h2Count < 2 ? "Pages with several sections are easier to scan and cover related subtopics." : null,
                h2Count < 2 ? "Add H2 sections around the main subtopics." : null,
                String.valueOf(h2Count), ">= 2 H2 sections", 1));
        int h3Count = f.doc().select("h3").size();
        out.add(sf("h3-present", SeoCategory.TITLES, "H3 headings",
                h3Count > 0 ? Severity.PASSED : Severity.INFO,
                h3Count > 0 ? h3Count + " H3 heading(s) were found."
                        : "No H3 headings were found; this is fine for short pages.",
                h3Count > 0 ? null : "H3s add hierarchy only when the content needs another level.",
                h3Count > 0 ? null : "Use H3s only when they clarify a real subsection.",
                String.valueOf(h3Count), "optional H3 structure", 1));
        int skips = headingOrderSkips(f.headingLevels());
        if (skips == 0) {
            out.add(sf("heading-order", SeoCategory.TITLES, "Heading order", Severity.PASSED,
                    "Heading levels are used in a logical order.", null, null, "0",
                    "no skipped heading levels", 2));
        } else {
            out.add(sf("heading-order", SeoCategory.TITLES, "Heading order", Severity.WARNING,
                    "Heading levels skip " + skips + " time(s) (for example H1 followed by H3).",
                    "Skipped levels weaken the outline for assistive technology and crawlers.",
                    "Do not skip heading levels; use H2 before H3.", String.valueOf(skips),
                    "no skipped heading levels", 2));
        }
        List<String> emptyHeadings = new ArrayList<>();
        for (Element heading : f.headings()) {
            if (heading.text().isBlank()) {
                emptyHeadings.add("<" + heading.tagName() + ">");
            }
        }
        out.add(sf("heading-empty", SeoCategory.TITLES, "Empty headings",
                emptyHeadings.isEmpty() ? Severity.PASSED : Severity.WARNING,
                emptyHeadings.isEmpty() ? "No empty headings were found."
                        : emptyHeadings.size() + " heading(s) have no visible text.",
                emptyHeadings.isEmpty() ? null : "Empty headings break the document outline.",
                emptyHeadings.isEmpty() ? null : "Remove empty headings or add descriptive text.",
                emptyHeadings.isEmpty() ? null : String.join(", ", limit(emptyHeadings)),
                "no empty headings", 2, emptyHeadings));
        out.add(sf("heading-count", SeoCategory.TITLES, "Heading count",
                f.headings().size() >= 3 ? Severity.PASSED : Severity.INFO,
                "The page contains " + f.headings().size() + " heading(s).",
                f.headings().size() < 3 ? "Few headings can make long content difficult to scan." : null,
                f.headings().size() < 3 ? "Add headings to break up the content." : null,
                String.valueOf(f.headings().size()), "3+ headings", 1));
        int maxDepth = f.headingLevels().stream().mapToInt(Integer::intValue).max().orElse(0);
        out.add(sf("heading-depth", SeoCategory.TITLES, "Heading depth",
                maxDepth <= 4 ? Severity.PASSED : Severity.INFO,
                "The deepest heading level used is H" + maxDepth + ".",
                maxDepth > 4 ? "Very deep heading levels often signal an overly complex outline." : null,
                maxDepth > 4 ? "Flatten the outline and remove unnecessary H5/H6 levels." : null,
                "H" + maxDepth, "H1–H4", 1));
        List<String> headingTexts = f.headings().eachText();
        List<String> titleTermsForHeadings = terms(f.title());
        long headingsWithTopic = headingTexts.stream().filter(text -> terms(text).stream()
                .anyMatch(titleTermsForHeadings::contains)).count();
        out.add(sf("heading-keyword", SeoCategory.TITLES, "Heading topic coverage",
                headingsWithTopic > 0 || titleTermsForHeadings.isEmpty() ? Severity.PASSED : Severity.INFO,
                headingsWithTopic + " heading(s) repeat a meaningful title term.",
                headingsWithTopic == 0 ? "Headings that echo the page topic improve scannability and relevance." : null,
                headingsWithTopic == 0 ? "Use the primary topic in at least one subheading." : null,
                String.valueOf(headingsWithTopic), "at least one aligned heading", 1));
        Map<String, Integer> headingFrequency = new LinkedHashMap<>();
        for (String heading : headingTexts) {
            if (!heading.isBlank()) {
                headingFrequency.merge(heading.toLowerCase(Locale.ROOT), 1, Integer::sum);
            }
        }
        List<String> duplicateHeadings = headingFrequency.entrySet().stream()
                .filter(entry -> entry.getValue() > 1).map(Map.Entry::getKey).limit(MAX_OFFENDERS).toList();
        out.add(sf("heading-duplicate", SeoCategory.TITLES, "Duplicate headings",
                duplicateHeadings.isEmpty() ? Severity.PASSED : Severity.INFO,
                duplicateHeadings.isEmpty() ? "No duplicate heading text was found."
                        : duplicateHeadings.size() + " heading phrase(s) are repeated.",
                duplicateHeadings.isEmpty() ? null : "Repeated headings can make sections hard to distinguish.",
                duplicateHeadings.isEmpty() ? null : "Rename repeated headings to clarify each section.",
                duplicateHeadings.isEmpty() ? null : String.join(", ", duplicateHeadings),
                "unique headings", 1, duplicateHeadings));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Meta and canonical                                                  */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> metadataFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        List<String> descriptions = metaContents(f.doc(), "description");
        String description = f.description();
        if (description.isBlank()) {
            out.add(sf("meta-description", SeoCategory.METADATA, "Meta description", Severity.CRITICAL,
                    "No meta description was found.",
                    "The meta description is used as the search snippet and strongly influences click-through rate.",
                    "Add a meta description of 70–160 characters.", null, "A meta description", 3));
        } else {
            out.add(sf("meta-description", SeoCategory.METADATA, "Meta description", Severity.PASSED,
                    "A meta description is present.", null, null, description, "A meta description", 3));
        }
        int length = description.length();
        if (length >= DESCRIPTION_MIN && length <= DESCRIPTION_MAX) {
            out.add(sf("meta-description-length", SeoCategory.METADATA, "Meta description length", Severity.PASSED,
                    "Meta description is " + length + " characters.", null, null, String.valueOf(length),
                    "70–160 characters", 2));
        } else {
            out.add(sf("meta-description-length", SeoCategory.METADATA, "Meta description length",
                    length == 0 ? Severity.UNAVAILABLE : Severity.WARNING,
                    length == 0 ? "Meta description length cannot be checked because it is missing."
                            : "Meta description is " + length + " characters; the recommended range is 70–160.",
                    "Too short descriptions waste snippet space; too long descriptions are truncated.",
                    length > DESCRIPTION_MAX ? "Shorten the meta description to 160 characters or fewer."
                            : "Lengthen the meta description to at least 70 characters.",
                    String.valueOf(length), "70–160 characters", 2));
        }
        int descriptionWords = description.isBlank() ? 0 : description.split("\\s+").length;
        out.add(sf("meta-description-word-count", SeoCategory.METADATA, "Meta description word count",
                descriptionWords >= 10 && descriptionWords <= 30 ? Severity.PASSED : Severity.INFO,
                "The meta description contains " + descriptionWords + " word(s).",
                descriptionWords < 10 ? "Very short descriptions may not communicate enough value." : null,
                descriptionWords < 10 ? "Add a concise benefit and a call to action." : null,
                String.valueOf(descriptionWords), "10–30 words", 1));
        out.add(sf("meta-description-multiple", SeoCategory.METADATA, "Multiple meta descriptions",
                descriptions.size() <= 1 ? Severity.PASSED : Severity.WARNING,
                descriptions.size() <= 1 ? "At most one meta description was found."
                        : descriptions.size() + " meta description tags were found.",
                descriptions.size() <= 1 ? null : "Multiple descriptions make the snippet unpredictable.",
                descriptions.size() <= 1 ? null : "Keep exactly one meta description.",
                String.valueOf(descriptions.size()), "exactly one description", 2, descriptions));
        boolean emptyDescription = descriptions.stream().anyMatch(value -> value == null || value.isBlank());
        out.add(sf("meta-description-empty", SeoCategory.METADATA, "Empty meta descriptions",
                emptyDescription ? Severity.WARNING : Severity.PASSED,
                emptyDescription ? "At least one meta description tag is empty."
                        : "No empty meta description tag was found.",
                emptyDescription ? "An empty description provides no snippet guidance." : null,
                emptyDescription ? "Remove the empty tag and write one useful description." : null,
                emptyDescription ? "empty" : "0 empty", "no empty descriptions", 2));
        out.add(sf("meta-description-duplicate-sitewide", SeoCategory.METADATA,
                "Duplicate meta descriptions across site", Severity.UNAVAILABLE,
                "Duplicate meta description detection across the site requires a site crawl.",
                "Repeated descriptions across many URLs can produce indistinguishable snippets.",
                "Compare descriptions in a full-site crawl or a bulk URL export.",
                "not checked", "unique description per page", 2));
        String lowerDescription = description.toLowerCase(Locale.ROOT);
        boolean hasCta = CTA_WORDS.stream().anyMatch(lowerDescription::contains);
        out.add(sf("meta-description-cta", SeoCategory.METADATA, "Meta description call to action",
                hasCta ? Severity.PASSED : Severity.INFO,
                hasCta ? "The meta description contains a call-to-action phrase."
                        : "The meta description has no obvious call to action.",
                hasCta ? null : "A clear action can improve click-through rate.",
                hasCta ? null : "Add a concise action such as Learn more or Get started.",
                hasCta ? "present" : "none", "optional CTA", 1));
        int descriptionPixels = (int) Math.round(length * 7.5);
        out.add(sf("meta-description-pixel-width", SeoCategory.METADATA, "Meta description pixel width",
                descriptionPixels <= 990 ? Severity.PASSED : Severity.INFO,
                "The description is approximately " + descriptionPixels + " pixels wide.",
                descriptionPixels > 990 ? "Long descriptions may be truncated in search results." : null,
                descriptionPixels > 990 ? "Keep the description under roughly 990 pixels." : null,
                descriptionPixels + " px", "<= 990 px", 1));
        String keywords = metaContent(f.doc(), "keywords");
        out.add(sf("meta-keywords", SeoCategory.METADATA, "Meta keywords",
                keywords.isBlank() ? Severity.PASSED : Severity.INFO,
                keywords.isBlank() ? "No meta keywords tag is used."
                        : "A meta keywords tag is present.",
                keywords.isBlank() ? null : "Google ignores meta keywords, and the tag can expose your keyword strategy.",
                keywords.isBlank() ? null : "Remove meta keywords unless another system requires it.",
                keywords.isBlank() ? null : keywords, "no meta keywords", 1));
        String author = metaContent(f.doc(), "author");
        out.add(sf("meta-author", SeoCategory.METADATA, "Author metadata",
                author.isBlank() ? Severity.INFO : Severity.PASSED,
                author.isBlank() ? "No meta author tag is present." : "The page declares an author: " + author + ".",
                author.isBlank() ? "Author metadata supports E-E-A-T and attribution but is not required." : null,
                author.isBlank() ? "Add a visible author and matching meta author where appropriate." : null,
                author.isBlank() ? null : author, "optional author", 1));
        String themeColor = metaContent(f.doc(), "theme-color");
        out.add(sf("meta-theme-color", SeoCategory.METADATA, "Theme color",
                themeColor.isBlank() ? Severity.INFO : Severity.PASSED,
                themeColor.isBlank() ? "No theme-color meta tag is present." : "Theme color: " + themeColor + ".",
                themeColor.isBlank() ? "Theme color improves browser chrome branding on mobile." : null,
                themeColor.isBlank() ? "Add <meta name=\"theme-color\" content=\"#...\">." : null,
                themeColor.isBlank() ? null : themeColor, "optional theme color", 1));
        for (String[] verification : List.of(
                new String[]{"meta-google-site-verification", "Google site verification", "google-site-verification"},
                new String[]{"meta-bing-site-verification", "Bing site verification", "msvalidate.01"})) {
            String content = metaContent(f.doc(), verification[2]);
            out.add(sf(verification[0], SeoCategory.METADATA, verification[1],
                    content.isBlank() ? Severity.INFO : Severity.PASSED,
                    content.isBlank() ? verification[1] + " is not declared." : verification[1] + " is declared.",
                    content.isBlank() ? "A verification tag is needed only when the site is registered with that tool." : null,
                    content.isBlank() ? null : "No change needed.", content.isBlank() ? null : "present",
                    "optional verification", 1));
        }
        for (String[] meta : List.of(
                new String[]{"meta-rating", "Content rating", "rating"},
                new String[]{"meta-distribution", "Content distribution", "distribution"},
                new String[]{"meta-revisit-after", "Revisit-after directive", "revisit-after"},
                new String[]{"meta-original-source", "Original source", "original-source"},
                new String[]{"meta-copyright", "Copyright metadata", "copyright"},
                new String[]{"meta-application-name", "Application name", "application-name"},
                new String[]{"meta-msapplication-tilecolor", "Tile color", "msapplication-TileColor"})) {
            String content = metaContent(f.doc(), meta[2]);
            out.add(sf(meta[0], SeoCategory.METADATA, meta[1],
                    content.isBlank() ? Severity.INFO : Severity.PASSED,
                    content.isBlank() ? meta[1] + " is not declared." : meta[1] + ": " + content + ".",
                    content.isBlank() ? "This optional metadata may be used by downstream consumers." : null,
                    content.isBlank() ? "Add it only if a publishing or distribution workflow requires it." : null,
                    content.isBlank() ? null : content, "optional metadata", 1));
        }

        List<String> canonicals = f.doc().select("link[rel=canonical]").stream()
                .map(link -> link.absUrl("href").isBlank() ? link.attr("href").trim() : link.absUrl("href"))
                .filter(value -> !value.isBlank()).toList();
        if (f.canonical().isBlank()) {
            out.add(sf("canonical", SeoCategory.METADATA, "Canonical URL", Severity.WARNING,
                    "No canonical URL was found.",
                    "A canonical consolidates duplicate URL variants and clarifies the preferred URL.",
                    "Add <link rel=\"canonical\" href=\"...\"> pointing at the preferred URL.",
                    null, "Self-referencing canonical URL", 2));
            out.add(sf("canonical-self", SeoCategory.METADATA, "Self-referencing canonical", Severity.UNAVAILABLE,
                    "A self-referencing canonical cannot be checked because no canonical exists.",
                    "A self-referencing canonical confirms the preferred URL and is typically the safest choice.",
                    "Add a canonical that points at the final URL.", null, "self-referencing canonical", 2));
            out.add(sf("canonical-absolute", SeoCategory.METADATA, "Absolute canonical", Severity.UNAVAILABLE,
                    "Canonical absolutism cannot be checked because no canonical exists.",
                    "Absolute canonical URLs are unambiguous across hosts and protocols.",
                    "Use an absolute https URL in the canonical element.", null, "absolute URL", 1));
            out.add(sf("canonical-host", SeoCategory.METADATA, "Canonical host", Severity.UNAVAILABLE,
                    "Canonical host alignment cannot be checked because no canonical exists.",
                    "A cross-host canonical tells search engines the content belongs elsewhere.",
                    "Use the final URL's host in the canonical.", null, "same host", 1));
            out.add(sf("canonical-trailing-slash", SeoCategory.METADATA, "Canonical slash consistency", Severity.UNAVAILABLE,
                    "Canonical slash consistency cannot be checked because no canonical exists.",
                    "Inconsistent trailing slashes can duplicate URLs.",
                    "Choose one slash convention and use it consistently.", null, "consistent canonical", 1));
            out.add(sf("canonical-conflict-og-url", SeoCategory.METADATA, "Canonical/og:url conflict",
                    Severity.UNAVAILABLE,
                    "Canonical and og:url cannot be compared because no canonical exists.",
                    "Conflicting canonical and social URLs send mixed signals.",
                    "Use the same preferred URL for canonical and og:url.", null, "matching URLs", 1));
        } else {
            out.add(sf("canonical", SeoCategory.METADATA, "Canonical URL", Severity.PASSED,
                    f.canonical() + " is declared as the canonical URL.", null, null, f.canonical(),
                    "Self-referencing canonical URL", 2, List.of(f.canonical())));
            boolean self = sameUrl(f.canonical(), f.finalUrl());
            out.add(sf("canonical-self", SeoCategory.METADATA, "Self-referencing canonical",
                    self ? Severity.PASSED : Severity.WARNING,
                    self ? "The canonical points at the audited final URL."
                            : "The canonical points at a different URL: " + f.canonical() + ".",
                    self ? null : "A cross-origin or non-self canonical tells search engines to index a different URL.",
                    self ? null : "Confirm the canonical is intentional; otherwise point it at the final URL.",
                    f.canonical(), "self-referencing canonical", 3, List.of(f.canonical())));
            URI canonicalUri = uriOf(f.canonical());
            boolean absolute = canonicalUri != null && canonicalUri.isAbsolute()
                    && canonicalUri.getHost() != null;
            out.add(sf("canonical-absolute", SeoCategory.METADATA, "Absolute canonical",
                    absolute ? Severity.PASSED : Severity.WARNING,
                    absolute ? "The canonical is an absolute URL." : "The canonical is not an absolute URL.",
                    absolute ? null : "Relative canonicals are resolved inconsistently by some tools.",
                    absolute ? null : "Use a fully qualified https URL in the canonical element.",
                    f.canonical(), "absolute URL", 1));
            boolean sameHost = canonicalUri != null
                    && normalizedHost(f.canonical()).equals(normalizedHost(f.finalUrl()));
            out.add(sf("canonical-host", SeoCategory.METADATA, "Canonical host",
                    sameHost ? Severity.PASSED : Severity.WARNING,
                    sameHost ? "The canonical host matches the final URL host."
                            : "The canonical host differs from the final URL host.",
                    sameHost ? null : "Cross-host canonicals are occasionally intentional, but often indicate a migration mistake.",
                    sameHost ? null : "Verify the canonical host and update it if the content belongs on this site.",
                    normalizedHost(f.canonical()) + " vs " + normalizedHost(f.finalUrl()),
                    "same host", 2));
            boolean slashMatch = slashSignature(f.canonical()).equals(slashSignature(f.finalUrl()));
            out.add(sf("canonical-trailing-slash", SeoCategory.METADATA, "Canonical slash consistency",
                    slashMatch ? Severity.PASSED : Severity.INFO,
                    slashMatch ? "The canonical uses the same trailing-slash form as the final URL."
                            : "The canonical and final URL differ in trailing-slash form.",
                    slashMatch ? null : "Different slash forms can be treated as separate URLs by some systems.",
                    slashMatch ? null : "Use the same slash convention in the canonical and internal links.",
                    f.canonical(), "consistent slash form", 1));
            String ogUrl = metaProperty(f.doc(), "og:url");
            boolean conflict = !ogUrl.isBlank() && !sameUrl(ogUrl, f.canonical());
            out.add(sf("canonical-conflict-og-url", SeoCategory.METADATA, "Canonical/og:url conflict",
                    conflict ? Severity.WARNING : Severity.PASSED,
                    conflict ? "Canonical and og:url point at different URLs."
                            : "Canonical and og:url do not conflict.",
                    conflict ? "Mixed preferred URLs can split sharing signals and confuse audits." : null,
                    conflict ? "Use the same canonical URL for og:url." : null,
                    "canonical=" + f.canonical() + (ogUrl.isBlank() ? "" : ", og:url=" + ogUrl),
                    "matching URLs", 1, List.of(f.canonical(), ogUrl)));
            out.add(sf("canonical-multiple", SeoCategory.METADATA, "Multiple canonical tags",
                    canonicals.size() <= 1 ? Severity.PASSED : Severity.WARNING,
                    canonicals.size() <= 1 ? "At most one canonical tag was found."
                            : canonicals.size() + " canonical tags were found.",
                    canonicals.size() <= 1 ? null : "Search engines may ignore all canonicals when several are declared.",
                    canonicals.size() <= 1 ? null : "Declare exactly one canonical URL.",
                    String.valueOf(canonicals.size()), "exactly one canonical", 2, canonicals));
        }
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Content                                                             */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> contentFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        int textLength = f.textLength();
        if (textLength >= CONTENT_MIN_CHARS) {
            out.add(sf("content-length", SeoCategory.CONTENT, "Content length", Severity.PASSED,
                    "The page contains " + textLength + " characters of visible text.", null, null,
                    String.valueOf(textLength), "at least " + CONTENT_MIN_CHARS + " characters", 2));
        } else {
            out.add(sf("content-length", SeoCategory.CONTENT, "Content length", Severity.WARNING,
                    "The page contains only " + textLength + " characters of visible text.",
                    "Thin pages often struggle to satisfy search intent and rank for competitive queries.",
                    "Add substantial, unique content to the page.", String.valueOf(textLength),
                    "at least " + CONTENT_MIN_CHARS + " characters", 2));
        }
        int wordCount = f.wordCount();
        out.add(sf("word-count", SeoCategory.CONTENT, "Word count",
                wordCount >= 300 ? Severity.PASSED : Severity.WARNING,
                "The page contains approximately " + wordCount + " word(s).",
                wordCount < 300 ? "Most competitive informational pages need more depth." : null,
                wordCount < 300 ? "Expand the page with unique, useful detail." : null,
                String.valueOf(wordCount), ">= 300 words", 2));
        double ratio = f.textRatio();
        out.add(sf("text-html-ratio", SeoCategory.CONTENT, "Text-to-HTML ratio",
                ratio >= 0.10 ? Severity.PASSED : Severity.INFO,
                "Visible text is " + Math.round(ratio * 100) + "% of the HTML source.",
                ratio < 0.10 ? "A very low ratio can indicate bloated markup or little indexable content." : null,
                ratio < 0.10 ? "Remove unnecessary inline markup and add useful content." : null,
                Math.round(ratio * 100) + "%", ">= 10%", 1));
        int paragraphs = f.doc().select("p").size();
        out.add(sf("paragraph-count", SeoCategory.CONTENT, "Paragraph structure",
                paragraphs >= 2 ? Severity.PASSED : Severity.INFO,
                paragraphs + " paragraph element(s) were found.",
                paragraphs < 2 ? "Short paragraph structure can make content hard to scan." : null,
                paragraphs < 2 ? "Break content into short, focused paragraphs." : null,
                String.valueOf(paragraphs), ">= 2 paragraphs", 1));
        int sentences = countSentences(f.bodyText());
        out.add(sf("sentence-count", SeoCategory.CONTENT, "Sentence count",
                sentences >= 5 ? Severity.PASSED : Severity.INFO,
                "Approximately " + sentences + " sentence(s) were detected.",
                sentences < 5 ? "Very short content may not answer the query in depth." : null,
                sentences < 5 ? "Add explanatory sentences that answer likely follow-up questions." : null,
                String.valueOf(sentences), ">= 5 sentences", 1));
        double avgSentence = sentences == 0 ? 0 : (double) wordCount / sentences;
        out.add(sf("avg-sentence-length", SeoCategory.CONTENT, "Average sentence length",
                avgSentence <= 25 ? Severity.PASSED : Severity.INFO,
                "The average sentence is " + Math.round(avgSentence * 10.0) / 10.0 + " words long.",
                avgSentence > 25 ? "Long sentences reduce readability, especially on mobile." : null,
                avgSentence > 25 ? "Split long sentences and aim for roughly 15–20 words." : null,
                Math.round(avgSentence * 10.0) / 10.0 + " words", "<= 25 words", 1));
        double readability = readabilityScore(wordCount, sentences);
        out.add(sf("readability", SeoCategory.CONTENT, "Readability (approximate)",
                readability >= 55 ? Severity.PASSED : Severity.INFO,
                "Approximate Flesch reading ease is " + Math.round(readability) + ".",
                readability < 55 ? "Complex prose can reduce engagement and comprehension." : null,
                readability < 55 ? "Use shorter sentences and simpler words." : null,
                String.valueOf(Math.round(readability)), ">= 55", 1));
        out.add(sf("thin-content", SeoCategory.CONTENT, "Thin content",
                wordCount >= 300 && textLength >= CONTENT_MIN_CHARS ? Severity.PASSED : Severity.WARNING,
                wordCount >= 300 && textLength >= CONTENT_MIN_CHARS ? "The page has a substantive amount of text."
                        : "The page looks thin relative to typical search results.",
                wordCount >= 300 && textLength >= CONTENT_MIN_CHARS ? null
                        : "Thin pages can be classified as low-value and may not rank.",
                wordCount >= 300 && textLength >= CONTENT_MIN_CHARS ? null
                        : "Add unique detail, examples or answers to related questions.",
                wordCount + " words", ">= 300 words", 3));
        List<String> titleTerms = terms(f.title());
        List<String> bodyTerms = terms(f.bodyText());
        long shared = titleTerms.stream().filter(bodyTerms::contains).count();
        out.add(sf("content-keyword", SeoCategory.CONTENT, "Topic coverage",
                shared > 0 || titleTerms.isEmpty() ? Severity.PASSED : Severity.INFO,
                shared > 0 ? "The body repeats " + shared + " meaningful title term(s)."
                        : "The body does not repeat meaningful terms from the title.",
                shared > 0 ? null : "The body should naturally cover the topic promised by the title.",
                shared > 0 ? null : "Use the primary topic and related entities naturally in the copy.",
                shared + " shared terms", "natural topic coverage", 1));
        Elements lists = f.doc().select("ul, ol");
        out.add(sf("content-lists", SeoCategory.CONTENT, "Lists and scannability",
                lists.isEmpty() ? Severity.INFO : Severity.PASSED,
                lists.isEmpty() ? "No ordered or unordered lists were found."
                        : lists.size() + " list element(s) were found.",
                lists.isEmpty() ? "Lists make steps and feature comparisons easier to scan." : null,
                lists.isEmpty() ? "Use lists for steps, features and comparisons." : null,
                String.valueOf(lists.size()), "optional lists", 1));
        Elements tables = f.doc().select("table");
        out.add(sf("content-tables", SeoCategory.CONTENT, "Tables",
                tables.isEmpty() ? Severity.INFO : Severity.PASSED,
                tables.isEmpty() ? "No data tables were found." : tables.size() + " table(s) were found.",
                tables.isEmpty() ? "Tables are useful only when the content has tabular data." : null,
                tables.isEmpty() ? null : "Add captions and header cells to improve accessibility.",
                String.valueOf(tables.size()), "optional tables", 1));
        long mediaCount = f.doc().select("img, video, audio, iframe").size();
        out.add(sf("content-media", SeoCategory.CONTENT, "Supporting media",
                mediaCount > 0 ? Severity.PASSED : Severity.INFO,
                mediaCount > 0 ? mediaCount + " media element(s) were found."
                        : "No images, video or audio were found.",
                mediaCount > 0 ? null : "Supporting media can improve engagement for visual or instructional topics.",
                mediaCount > 0 ? null : "Add relevant media only when it improves the answer.",
                String.valueOf(mediaCount), "optional media", 1));
        boolean faq = f.structuredData().types().stream().anyMatch(type -> type.equalsIgnoreCase("FAQPage"));
        boolean faqText = f.doc().select("details, [class*=faq], [id*=faq]").size() > 0;
        out.add(sf("content-faq", SeoCategory.CONTENT, "FAQ content",
                faq || faqText ? Severity.PASSED : Severity.INFO,
                faq || faqText ? "FAQ-style content or markup was detected."
                        : "No FAQ-style content was detected.",
                faq || faqText ? null : "FAQ sections can answer long-tail questions and improve usefulness.",
                faq || faqText ? null : "Add a short FAQ only when the questions are genuinely useful.",
                faq ? "FAQPage JSON-LD" : faqText ? "FAQ section" : "none", "optional FAQ", 1));
        int questions = f.bodyText().split("\\?").length - 1;
        out.add(sf("content-questions", SeoCategory.CONTENT, "Question coverage",
                questions > 0 ? Severity.PASSED : Severity.INFO,
                questions + " question mark(s) were found in the visible text.",
                questions > 0 ? null : "Question-led content can match conversational search intent.",
                questions > 0 ? null : "Address the main questions a searcher is likely to ask.",
                String.valueOf(questions), "optional questions", 1));
        String date = firstNonBlank(metaProperty(f.doc(), "article:modified_time"),
                metaProperty(f.doc(), "article:published_time"), firstAttr(f.doc(), "time[datetime]", "datetime"));
        out.add(sf("content-date", SeoCategory.CONTENT, "Content freshness",
                date.isBlank() ? Severity.INFO : Severity.PASSED,
                date.isBlank() ? "No article date metadata was found." : "Content date metadata: " + date + ".",
                date.isBlank() ? "Visible dates and dateModified help users judge freshness." : null,
                date.isBlank() ? "Add a visible updated date and matching schema where appropriate." : null,
                date.isBlank() ? null : date, "optional date metadata", 1, date.isBlank() ? List.of() : List.of(date)));
        String author = firstNonBlank(metaContent(f.doc(), "author"), firstAttr(f.doc(), "[rel=author]", "href"));
        out.add(sf("content-author", SeoCategory.CONTENT, "Author attribution",
                author.isBlank() ? Severity.INFO : Severity.PASSED,
                author.isBlank() ? "No author attribution was found." : "Author signal: " + author + ".",
                author.isBlank() ? "Visible authorship supports trust and E-E-A-T for expertise topics." : null,
                author.isBlank() ? "Add a visible author with a bio or profile link." : null,
                author.isBlank() ? null : author, "optional author", 1));
        String lowerText = f.bodyText().toLowerCase(Locale.ROOT);
        boolean cta = CTA_WORDS.stream().anyMatch(lowerText::contains);
        out.add(sf("content-cta", SeoCategory.CONTENT, "Call to action",
                cta ? Severity.PASSED : Severity.INFO,
                cta ? "A call-to-action phrase was found in the visible text."
                        : "No obvious call to action was found.",
                cta ? null : "A next step can turn informational visits into conversions.",
                cta ? null : "Add one clear action that fits the page intent.",
                cta ? "present" : "none", "optional CTA", 1));
        boolean trust = f.anchors().stream().anyMatch(anchor -> TRUST_WORDS.stream()
                .anyMatch(word -> anchor.text().toLowerCase(Locale.ROOT).contains(word)));
        out.add(sf("content-trust", SeoCategory.CONTENT, "Trust links",
                trust ? Severity.PASSED : Severity.INFO,
                trust ? "About, contact or policy links were found."
                        : "No obvious trust or policy links were found.",
                trust ? null : "Trust pages help users and quality raters understand who published the content.",
                trust ? null : "Link to about, contact and privacy pages where applicable.",
                trust ? "present" : "none", "optional trust links", 1));
        out.add(sf("content-duplicate-sitewide", SeoCategory.CONTENT, "Duplicate content across site",
                Severity.UNAVAILABLE,
                "Cross-page duplicate content detection requires a site crawl.",
                "Near-duplicate pages can compete with each other and dilute rankings.",
                "Run a full-site crawl and consolidate overlapping URLs.",
                "not checked", "unique page content", 2));
        int headings = f.headings().size();
        double wordsPerHeading = headings == 0 ? wordCount : (double) wordCount / headings;
        out.add(sf("content-heading-ratio", SeoCategory.CONTENT, "Words per heading",
                wordsPerHeading <= 300 ? Severity.PASSED : Severity.INFO,
                "There are approximately " + Math.round(wordsPerHeading) + " words per heading.",
                wordsPerHeading > 300 ? "Long unbroken sections are hard to scan." : null,
                wordsPerHeading > 300 ? "Add subheadings to break up long sections." : null,
                String.valueOf(Math.round(wordsPerHeading)), "<= 300 words per heading", 1));
        int links = f.links().total();
        double linkDensity = wordCount == 0 ? 0 : (double) links / wordCount;
        out.add(sf("content-link-density", SeoCategory.CONTENT, "Link density",
                linkDensity <= 0.15 ? Severity.PASSED : Severity.INFO,
                "The page has roughly " + links + " link(s) for " + wordCount + " words.",
                linkDensity > 0.15 ? "Very high link density can look navigational or spammy." : null,
                linkDensity > 0.15 ? "Reduce repetitive navigation links in the main content." : null,
                String.format(Locale.ROOT, "%.2f", linkDensity), "<= 0.15 links/word", 1));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Images                                                              */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> imageFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        Elements images = f.images();
        List<String> missingAlt = new ArrayList<>();
        List<String> emptyAlt = new ArrayList<>();
        List<String> longAlt = new ArrayList<>();
        List<String> missingDimensions = new ArrayList<>();
        List<String> notLazy = new ArrayList<>();
        List<String> noSrcset = new ArrayList<>();
        List<String> oldFormats = new ArrayList<>();
        List<String> dataUris = new ArrayList<>();
        List<String> longFiles = new ArrayList<>();
        int withAlt = 0;
        for (Element image : images) {
            String src = absoluteResource(f.finalUrl(), image.attr("src"));
            if (!image.hasAttr("alt")) {
                addLimited(missingAlt, src.isBlank() ? "<img>" : src);
            } else {
                withAlt++;
                String alt = image.attr("alt").trim();
                if (alt.isBlank()) {
                    addLimited(emptyAlt, src.isBlank() ? "<img alt=\"\">" : src);
                }
                if (alt.length() > 125) {
                    addLimited(longAlt, src.isBlank() ? alt : src + " (" + alt.length() + " chars)");
                }
            }
            if (image.attr("width").isBlank() || image.attr("height").isBlank()) {
                addLimited(missingDimensions, src.isBlank() ? "<img>" : src);
            }
            if (!image.hasAttr("loading") || !"lazy".equalsIgnoreCase(image.attr("loading"))) {
                addLimited(notLazy, src.isBlank() ? "<img>" : src);
            }
            if (!image.hasAttr("srcset") && !image.hasAttr("sizes")) {
                addLimited(noSrcset, src.isBlank() ? "<img>" : src);
            }
            if (!src.isBlank() && !src.matches("(?i).*\\.(webp|avif|svg)(\\?.*)?$")) {
                addLimited(oldFormats, src);
            }
            if (image.attr("src").toLowerCase(Locale.ROOT).startsWith("data:")) {
                addLimited(dataUris, "data URI image");
            }
            if (!src.isBlank() && src.length() > 120) {
                addLimited(longFiles, src);
            }
        }
        if (images.isEmpty()) {
            out.add(sf("img-alt-coverage", SeoCategory.IMAGES, "Image alt text", Severity.PASSED,
                    "No images were found on the page.", null, null, "0 images", "all images have alt text", 2));
        } else if (withAlt == images.size()) {
            out.add(sf("img-alt-coverage", SeoCategory.IMAGES, "Image alt text", Severity.PASSED,
                    "All " + images.size() + " image(s) have an alt attribute.", null, null,
                    String.valueOf(images.size()), "all images have alt text", 2));
        } else {
            out.add(sf("img-alt-coverage", SeoCategory.IMAGES, "Image alt text", Severity.WARNING,
                    (images.size() - withAlt) + " of " + images.size() + " image(s) are missing an alt attribute.",
                    "Alt text makes images accessible and gives search engines a textual description.",
                    "Add descriptive alt text to every image (use alt=\"\" for decorative images).",
                    String.join(", ", missingAlt), "all images have alt text", 3, missingAlt));
        }
        out.add(sf("img-alt-empty", SeoCategory.IMAGES, "Empty alt text",
                images.isEmpty() ? Severity.UNAVAILABLE : emptyAlt.isEmpty() ? Severity.PASSED : Severity.INFO,
                images.isEmpty() ? "No images exist, so empty alt text cannot be checked."
                        : emptyAlt.isEmpty() ? "No image has an empty alt attribute."
                        : emptyAlt.size() + " image(s) use empty alt text (valid only for decorative images).",
                emptyAlt.isEmpty() ? null : "Empty alt is correct for decoration but hides informative images from accessibility tools.",
                emptyAlt.isEmpty() ? null : "Add descriptive alt text to informative images.",
                String.valueOf(emptyAlt.size()), "empty alt only for decorative images", 1, emptyAlt));
        out.add(sf("img-alt-length", SeoCategory.IMAGES, "Alt text length",
                longAlt.isEmpty() ? Severity.PASSED : Severity.INFO,
                longAlt.isEmpty() ? "No alt text exceeds 125 characters."
                        : longAlt.size() + " alt text value(s) exceed 125 characters.",
                longAlt.isEmpty() ? null : "Overly long alt text is cumbersome for screen readers.",
                longAlt.isEmpty() ? null : "Keep alt text concise and descriptive.",
                String.valueOf(longAlt.size()), "<= 125 characters", 1, longAlt));
        out.add(sf("img-dimensions", SeoCategory.IMAGES, "Image dimensions",
                images.isEmpty() ? Severity.UNAVAILABLE : missingDimensions.isEmpty() ? Severity.PASSED : Severity.WARNING,
                images.isEmpty() ? "No images exist, so dimensions cannot be checked."
                        : missingDimensions.isEmpty() ? "All images declare width and height."
                        : missingDimensions.size() + " image(s) do not declare width and height.",
                missingDimensions.isEmpty() ? null : "Missing dimensions cause layout shifts that hurt Core Web Vitals.",
                missingDimensions.isEmpty() ? null : "Add intrinsic width and height attributes.",
                String.valueOf(missingDimensions.size()), "width and height on every image", 2, missingDimensions));
        out.add(sf("img-lazy", SeoCategory.IMAGES, "Lazy-loaded images",
                images.isEmpty() ? Severity.UNAVAILABLE : notLazy.isEmpty() ? Severity.PASSED : Severity.INFO,
                images.isEmpty() ? "No images exist, so lazy loading cannot be checked."
                        : notLazy.isEmpty() ? "Every image uses loading=\"lazy\"."
                        : notLazy.size() + " image(s) do not use loading=\"lazy\".",
                notLazy.isEmpty() ? null : "Lazy loading offscreen images reduces initial network work.",
                notLazy.isEmpty() ? null : "Add loading=\"lazy\" to below-the-fold images.",
                String.valueOf(notLazy.size()), "below-the-fold images lazy-loaded", 1, notLazy));
        out.add(sf("img-srcset", SeoCategory.IMAGES, "Responsive images",
                images.isEmpty() ? Severity.UNAVAILABLE : noSrcset.isEmpty() ? Severity.PASSED : Severity.INFO,
                images.isEmpty() ? "No images exist, so srcset cannot be checked."
                        : noSrcset.isEmpty() ? "Every image offers responsive sources."
                        : noSrcset.size() + " image(s) have no srcset/sizes.",
                noSrcset.isEmpty() ? null : "Responsive sources avoid downloading desktop-sized files on mobile.",
                noSrcset.isEmpty() ? null : "Add srcset and sizes for content images.",
                String.valueOf(noSrcset.size()), "responsive image sources", 1, noSrcset));
        out.add(sf("img-modern-format", SeoCategory.IMAGES, "Modern image formats",
                images.isEmpty() ? Severity.UNAVAILABLE : oldFormats.isEmpty() ? Severity.PASSED : Severity.INFO,
                images.isEmpty() ? "No images exist, so formats cannot be checked."
                        : oldFormats.isEmpty() ? "All image URLs use WebP, AVIF or SVG."
                        : oldFormats.size() + " image(s) do not use a modern format.",
                oldFormats.isEmpty() ? null : "Modern formats are usually smaller at equivalent quality.",
                oldFormats.isEmpty() ? null : "Serve WebP or AVIF with an appropriate fallback.",
                String.valueOf(oldFormats.size()), "WebP/AVIF/SVG", 1, oldFormats));
        int figures = f.doc().select("figure").size();
        int captions = f.doc().select("figcaption").size();
        out.add(sf("img-figure-caption", SeoCategory.IMAGES, "Figure captions",
                images.isEmpty() ? Severity.UNAVAILABLE : captions > 0 ? Severity.PASSED : Severity.INFO,
                images.isEmpty() ? "No images exist, so captions cannot be checked."
                        : captions + " figcaption element(s) were found for " + figures + " figure(s).",
                captions == 0 ? "Captions add context and can surface image-related queries." : null,
                captions == 0 ? "Add a caption when the image benefits from context." : null,
                String.valueOf(captions), "optional captions", 1));
        out.add(sf("img-count", SeoCategory.IMAGES, "Image count",
                images.size() <= 50 ? Severity.PASSED : Severity.INFO,
                images.size() + " image(s) were found.",
                images.size() > 50 ? "Many images can make the page heavy, especially without lazy loading." : null,
                images.size() > 50 ? "Lazy-load and compress offscreen images." : null,
                String.valueOf(images.size()), "<= 50 images", 1));
        List<String> titleAttrs = images.stream().filter(image -> !image.attr("title").isBlank())
                .map(image -> absoluteResource(f.finalUrl(), image.attr("src"))).limit(MAX_OFFENDERS).toList();
        out.add(sf("img-title-attr", SeoCategory.IMAGES, "Image title attributes",
                titleAttrs.isEmpty() ? Severity.PASSED : Severity.INFO,
                titleAttrs.isEmpty() ? "No image relies on a title attribute for its description."
                        : titleAttrs.size() + " image(s) use a title attribute.",
                titleAttrs.isEmpty() ? null : "Title attributes are not a substitute for alt text and are inconsistently exposed.",
                titleAttrs.isEmpty() ? null : "Use alt text for the description and remove redundant title attributes.",
                String.valueOf(titleAttrs.size()), "alt instead of title", 1, titleAttrs));
        out.add(sf("img-long-filename", SeoCategory.IMAGES, "Image filenames",
                longFiles.isEmpty() ? Severity.PASSED : Severity.INFO,
                longFiles.isEmpty() ? "No image URL is excessively long."
                        : longFiles.size() + " image URL(s) exceed 120 characters.",
                longFiles.isEmpty() ? null : "Short, descriptive filenames are easier to manage and can add context.",
                longFiles.isEmpty() ? null : "Rename images to short, descriptive, hyphenated filenames.",
                String.valueOf(longFiles.size()), "<= 120 characters", 1, longFiles));
        out.add(sf("img-data-uri", SeoCategory.IMAGES, "Embedded images",
                dataUris.isEmpty() ? Severity.PASSED : Severity.INFO,
                dataUris.isEmpty() ? "No data URI images were found."
                        : dataUris.size() + " image(s) use data URIs.",
                dataUris.isEmpty() ? null : "Large data URIs inflate the HTML document and cannot be cached separately.",
                dataUris.isEmpty() ? null : "Serve images as cacheable files unless they are tiny.",
                String.valueOf(dataUris.size()), "external image files", 1, dataUris));
        out.add(sf("img-broken", SeoCategory.IMAGES, "Broken image responses", Severity.UNAVAILABLE,
                "Image responses are not probed in this single-page static audit.",
                "Broken images create a poor user experience and can waste crawl budget.",
                "Enable an image crawl or check the URLs in a monitoring tool.",
                "not checked", "all image URLs return 2xx", 2));
        out.add(sf("img-file-size", SeoCategory.IMAGES, "Image file size", Severity.UNAVAILABLE,
                "Image byte sizes are not downloaded in this static HTML audit.",
                "Oversized images are one of the most common causes of slow LCP.",
                "Use PageSpeed Insights or an image CDN report to review image weight.",
                "not checked", "optimised image sizes", 2));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Links                                                               */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> linkFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        LinkInfo links = f.links();
        if (links.internal() > 0) {
            out.add(sf("internal-links", SeoCategory.LINKS, "Internal links", Severity.PASSED,
                    "The page contains " + links.internal() + " internal link(s).", null, null,
                    String.valueOf(links.internal()), "at least one internal link", 2,
                    links.internalHrefs()));
        } else {
            out.add(sf("internal-links", SeoCategory.LINKS, "Internal links", Severity.WARNING,
                    "No internal links were found.",
                    "Internal links help crawlers discover pages and distribute authority.",
                    "Add contextual internal links to related pages.", "0", "at least one internal link", 2));
        }
        out.add(sf("external-links", SeoCategory.LINKS, "External links", Severity.INFO,
                "The page links to " + links.external() + " external site(s).", null, null,
                String.valueOf(links.external()), null, 1, links.externalHrefs()));
        if (links.broken().isEmpty()) {
            out.add(sf("broken-links", SeoCategory.LINKS, "Broken links", Severity.PASSED,
                    "No broken internal links were detected in the checked sample.", null, null,
                    "0 broken", "0 broken internal links", 3));
        } else {
            List<String> affected = links.broken().stream()
                    .map(link -> link.url() + " (HTTP " + link.status() + ")").limit(MAX_OFFENDERS).toList();
            out.add(sf("broken-links", SeoCategory.LINKS, "Broken links", Severity.WARNING,
                    links.broken().size() + " internal link(s) returned an error status.",
                    "Broken links frustrate users and can waste crawl budget.",
                    "Fix or remove the broken links.",
                    String.join(", ", affected), "0 broken internal links", 3, affected));
        }
        long internalNofollow = f.anchors().stream().filter(anchor -> isInternal(anchor, f.finalUrl())
                && anchor.attr("rel").toLowerCase(Locale.ROOT).contains("nofollow")).count();
        out.add(sf("internal-nofollow", SeoCategory.LINKS, "Nofollow on internal links",
                internalNofollow == 0 ? Severity.PASSED : Severity.WARNING,
                internalNofollow == 0 ? "No internal link is marked nofollow."
                        : internalNofollow + " internal link(s) are marked nofollow.",
                internalNofollow == 0 ? null : "Nofollow on internal links can slow discovery and dilute PageRank flow.",
                internalNofollow == 0 ? null : "Remove nofollow from internal navigation and contextual links.",
                String.valueOf(internalNofollow), "0 internal nofollow links", 2));
        long externalNofollow = f.anchors().stream().filter(anchor -> !isInternal(anchor, f.finalUrl())
                && anchor.attr("rel").toLowerCase(Locale.ROOT).contains("nofollow")).count();
        out.add(sf("external-nofollow", SeoCategory.LINKS, "Nofollow on external links", Severity.INFO,
                externalNofollow + " external link(s) are marked nofollow.",
                "Nofollow on external links is a legitimate editorial choice.", null,
                String.valueOf(externalNofollow), "intentional external nofollow", 1));
        List<String> emptyAnchors = f.anchors().stream()
                .filter(anchor -> anchor.text().isBlank() && anchor.select("img[alt]").isEmpty())
                .map(anchor -> anchor.absUrl("href")).filter(url -> !url.isBlank()).limit(MAX_OFFENDERS).toList();
        out.add(sf("empty-anchor", SeoCategory.LINKS, "Empty anchor text",
                emptyAnchors.isEmpty() ? Severity.PASSED : Severity.WARNING,
                emptyAnchors.isEmpty() ? "No anchor with empty text was found."
                        : emptyAnchors.size() + " link(s) have no visible or accessible anchor text.",
                emptyAnchors.isEmpty() ? null : "Empty anchors give search engines no description of the target page.",
                emptyAnchors.isEmpty() ? null : "Add descriptive text or an image alt attribute.",
                String.valueOf(emptyAnchors.size()), "descriptive anchor text", 2, emptyAnchors));
        List<String> genericAnchors = f.anchors().stream()
                .filter(anchor -> GENERIC_ANCHORS.contains(anchor.text().trim().toLowerCase(Locale.ROOT)))
                .map(anchor -> anchor.text().trim() + " -> " + anchor.absUrl("href"))
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("generic-anchor", SeoCategory.LINKS, "Generic anchor text",
                genericAnchors.isEmpty() ? Severity.PASSED : Severity.INFO,
                genericAnchors.isEmpty() ? "No generic anchor text was found."
                        : genericAnchors.size() + " link(s) use generic anchor text.",
                genericAnchors.isEmpty() ? null : "Generic anchors describe neither the target nor the context.",
                genericAnchors.isEmpty() ? null : "Use anchor text that describes the destination.",
                String.valueOf(genericAnchors.size()), "descriptive anchor text", 1, genericAnchors));
        List<String> unsafeBlank = f.anchors().stream()
                .filter(anchor -> "blank".equalsIgnoreCase(anchor.attr("target")))
                .filter(anchor -> !anchor.attr("rel").toLowerCase(Locale.ROOT).contains("noopener")
                        && !anchor.attr("rel").toLowerCase(Locale.ROOT).contains("noreferrer"))
                .map(anchor -> anchor.absUrl("href")).filter(url -> !url.isBlank())
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("target-blank-rel", SeoCategory.LINKS, "Target blank safety",
                unsafeBlank.isEmpty() ? Severity.PASSED : Severity.WARNING,
                unsafeBlank.isEmpty() ? "Every target=\"_blank\" link uses noopener or noreferrer."
                        : unsafeBlank.size() + " target=\"_blank\" link(s) omit noopener/noreferrer.",
                unsafeBlank.isEmpty() ? null : "Without noopener, the opened page can access window.opener.",
                unsafeBlank.isEmpty() ? null : "Add rel=\"noopener noreferrer\" to target=\"_blank\" links.",
                String.valueOf(unsafeBlank.size()), "safe target blank links", 2, unsafeBlank));
        List<String> externalBlank = f.anchors().stream()
                .filter(anchor -> "blank".equalsIgnoreCase(anchor.attr("target"))
                        && !isInternal(anchor, f.finalUrl()))
                .map(anchor -> anchor.absUrl("href")).limit(MAX_OFFENDERS).toList();
        out.add(sf("external-new-tab", SeoCategory.LINKS, "External links opening new tabs", Severity.INFO,
                externalBlank.isEmpty() ? "No external link opens in a new tab."
                        : externalBlank.size() + " external link(s) open in a new tab.",
                "Opening new tabs can surprise users and is best reserved for clearly labeled resources.",
                null, String.valueOf(externalBlank.size()), "intentional new-tab behaviour", 1, externalBlank));
        double internalRatio = links.total() == 0 ? 0 : (double) links.internal() / links.total();
        out.add(sf("internal-link-ratio", SeoCategory.LINKS, "Internal link ratio",
                links.total() == 0 ? Severity.INFO : internalRatio >= 0.5 ? Severity.PASSED : Severity.INFO,
                String.format(Locale.ROOT, "%.0f%% of links are internal.", internalRatio * 100),
                links.total() == 0 ? "No links exist, so the ratio is not meaningful."
                        : internalRatio < 0.5 ? "A low internal ratio may limit discovery of your own pages." : null,
                links.total() == 0 ? null : internalRatio < 0.5 ? "Add more contextual internal links." : null,
                String.format(Locale.ROOT, "%.0f%%", internalRatio * 100), ">= 50% internal", 1));
        out.add(sf("link-count-100", SeoCategory.LINKS, "Link count",
                links.total() <= LINK_COUNT_WARN ? Severity.PASSED : Severity.WARNING,
                "The page contains " + links.total() + " link(s).",
                links.total() > LINK_COUNT_WARN ? "Very high link counts can bury important links and look manipulative." : null,
                links.total() > LINK_COUNT_WARN ? "Reduce repetitive links and keep the primary navigation focused." : null,
                String.valueOf(links.total()), "<= " + LINK_COUNT_WARN + " links", 2));
        List<String> parameterLinks = links.internalHrefs().stream().filter(url -> url.contains("?"))
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("link-param", SeoCategory.LINKS, "Parameterised internal links",
                parameterLinks.isEmpty() ? Severity.PASSED : Severity.INFO,
                parameterLinks.isEmpty() ? "No parameterised internal links were found."
                        : parameterLinks.size() + " internal link(s) contain query parameters.",
                parameterLinks.isEmpty() ? null : "Tracking or filter parameters can create duplicate crawl paths.",
                parameterLinks.isEmpty() ? null : "Canonicalise parameter variants and avoid tracking parameters in links.",
                String.valueOf(parameterLinks.size()), "clean internal URLs", 1, parameterLinks));
        List<String> fragmentLinks = f.anchors().stream().filter(anchor -> anchor.attr("href").contains("#"))
                .map(anchor -> anchor.absUrl("href")).filter(url -> !url.isBlank()).limit(MAX_OFFENDERS).toList();
        out.add(sf("link-fragment", SeoCategory.LINKS, "Fragment links", Severity.INFO,
                fragmentLinks.isEmpty() ? "No fragment links were found."
                        : fragmentLinks.size() + " fragment link(s) were found.",
                "Fragment links are useful for navigation but are not separate indexable pages.", null,
                String.valueOf(fragmentLinks.size()), "intentional fragments", 1, fragmentLinks));
        List<String> mailto = f.anchors().stream().map(anchor -> anchor.attr("href"))
                .filter(href -> href.toLowerCase(Locale.ROOT).startsWith("mailto:")).limit(MAX_OFFENDERS).toList();
        out.add(sf("link-mailto", SeoCategory.LINKS, "Mailto links",
                mailto.isEmpty() ? Severity.PASSED : Severity.INFO,
                mailto.isEmpty() ? "No mailto link was found." : mailto.size() + " mailto link(s) were found.",
                mailto.isEmpty() ? null : "Mailto links are usable but may expose addresses to scrapers.",
                mailto.isEmpty() ? null : "Use a contact form or obfuscate the address if spam is a concern.",
                String.valueOf(mailto.size()), "intentional mailto links", 1, mailto));
        List<String> tel = f.anchors().stream().map(anchor -> anchor.attr("href"))
                .filter(href -> href.toLowerCase(Locale.ROOT).startsWith("tel:")).limit(MAX_OFFENDERS).toList();
        out.add(sf("link-tel", SeoCategory.LINKS, "Telephone links",
                tel.isEmpty() ? Severity.PASSED : Severity.PASSED,
                tel.isEmpty() ? "No telephone link was found." : tel.size() + " telephone link(s) were found.",
                null, null, String.valueOf(tel.size()), "optional telephone links", 1, tel));
        List<String> javascriptLinks = f.anchors().stream().map(anchor -> anchor.attr("href"))
                .filter(href -> href.toLowerCase(Locale.ROOT).startsWith("javascript:"))
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("link-javascript", SeoCategory.LINKS, "JavaScript links",
                javascriptLinks.isEmpty() ? Severity.PASSED : Severity.WARNING,
                javascriptLinks.isEmpty() ? "No javascript: links were found."
                        : javascriptLinks.size() + " javascript: link(s) were found.",
                javascriptLinks.isEmpty() ? null : "JavaScript links are often not crawlable and break keyboard navigation.",
                javascriptLinks.isEmpty() ? null : "Use a real URL and progressive enhancement.",
                String.valueOf(javascriptLinks.size()), "0 javascript: links", 2, javascriptLinks));
        long relativeLinks = f.anchors().stream().filter(anchor -> !anchor.attr("href").isBlank()
                && !anchor.attr("href").matches("(?i)^(https?:|mailto:|tel:|javascript:|#).*")).count();
        out.add(sf("link-relative", SeoCategory.LINKS, "Relative links", Severity.INFO,
                relativeLinks + " relative link(s) were found.",
                "Relative links are valid but absolute URLs are less ambiguous in syndicated content.", null,
                String.valueOf(relativeLinks), "intentional link style", 1));
        long titledLinks = f.anchors().stream().filter(anchor -> !anchor.attr("title").isBlank()).count();
        out.add(sf("link-title", SeoCategory.LINKS, "Link title attributes", Severity.INFO,
                titledLinks + " link(s) use a title attribute.",
                "Title attributes are inconsistently exposed and are not a substitute for descriptive anchor text.",
                null, String.valueOf(titledLinks), "optional title attributes", 1));
        Map<String, Set<String>> anchorTargets = new LinkedHashMap<>();
        for (Element anchor : f.anchors()) {
            String text = anchor.text().trim().toLowerCase(Locale.ROOT);
            if (!text.isBlank()) {
                anchorTargets.computeIfAbsent(text, ignored -> new LinkedHashSet<>())
                        .add(anchor.absUrl("href"));
            }
        }
        List<String> duplicateAnchors = anchorTargets.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1).map(Map.Entry::getKey)
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("anchor-duplicate", SeoCategory.LINKS, "Duplicate anchor text",
                duplicateAnchors.isEmpty() ? Severity.PASSED : Severity.INFO,
                duplicateAnchors.isEmpty() ? "No anchor text points at multiple different URLs."
                        : duplicateAnchors.size() + " anchor phrase(s) point at different URLs.",
                duplicateAnchors.isEmpty() ? null : "Reused anchor text can make link context ambiguous.",
                duplicateAnchors.isEmpty() ? null : "Make anchor text specific to each destination.",
                String.valueOf(duplicateAnchors.size()), "unique anchor context", 1, duplicateAnchors));
        long navLinks = f.doc().select("nav a[href]").size();
        out.add(sf("nav-links", SeoCategory.LINKS, "Navigation links",
                navLinks > 0 ? Severity.PASSED : Severity.INFO,
                navLinks + " link(s) were found inside <nav>.",
                navLinks == 0 ? "A nav element is optional but helps identify primary site navigation." : null,
                navLinks == 0 ? "Wrap primary navigation in <nav> with a descriptive label." : null,
                String.valueOf(navLinks), "optional navigation", 1));
        long footerLinks = f.doc().select("footer a[href]").size();
        out.add(sf("footer-links", SeoCategory.LINKS, "Footer links",
                footerLinks > 0 ? Severity.PASSED : Severity.INFO,
                footerLinks + " link(s) were found inside <footer>.",
                footerLinks == 0 ? "Footer links are optional but often carry trust and policy pages." : null,
                footerLinks == 0 ? "Add important policy and trust links to the footer." : null,
                String.valueOf(footerLinks), "optional footer links", 1));
        long breadcrumbs = f.doc().select("[aria-label*=breadcrumb i], .breadcrumb, .breadcrumbs, nav[aria-label*=breadcrumb i]").size();
        out.add(sf("breadcrumb-links", SeoCategory.LINKS, "Breadcrumb navigation",
                breadcrumbs > 0 ? Severity.PASSED : Severity.INFO,
                breadcrumbs > 0 ? "Breadcrumb navigation was detected."
                        : "No breadcrumb navigation was detected.",
                breadcrumbs > 0 ? null : "Breadcrumbs clarify site hierarchy and can enrich search results.",
                breadcrumbs > 0 ? null : "Add breadcrumb navigation and BreadcrumbList schema where relevant.",
                String.valueOf(breadcrumbs), "optional breadcrumbs", 1));
        out.add(sf("orphan-pages", SeoCategory.LINKS, "Orphan pages", Severity.UNAVAILABLE,
                "Orphan-page detection requires crawling the whole site and its sitemap.",
                "Orphan pages have no internal links, so crawlers may never discover them.",
                "Run a full-site crawl and compare the URL inventory with sitemap URLs.",
                "not checked", "no orphan pages", 2));
        out.add(sf("click-depth", SeoCategory.LINKS, "Click depth",
                Severity.UNAVAILABLE,
                "Click depth is a site-graph measurement and cannot be calculated from one page.",
                "Pages more than three clicks from the homepage can be crawled less often.",
                "Use a site crawl to measure click depth from the homepage.",
                "not checked", "<= 3 clicks from home", 2));
        List<String> longLinkUrls = links.allHrefs().stream().filter(url -> url.length() > 2048)
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("link-url-length", SeoCategory.LINKS, "Link URL length",
                longLinkUrls.isEmpty() ? Severity.PASSED : Severity.INFO,
                longLinkUrls.isEmpty() ? "No link URL exceeds 2048 characters."
                        : longLinkUrls.size() + " link URL(s) exceed 2048 characters.",
                longLinkUrls.isEmpty() ? null : "Extremely long URLs are fragile and may be truncated.",
                longLinkUrls.isEmpty() ? null : "Shorten URLs and avoid embedding large data payloads.",
                String.valueOf(longLinkUrls.size()), "<= 2048 characters", 1, longLinkUrls));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Social metadata                                                     */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> socialFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        if (metaProperty(f.doc(), "og:title").isBlank()) {
            missing.add("og:title");
        }
        if (metaProperty(f.doc(), "og:description").isBlank()) {
            missing.add("og:description");
        }
        if (metaProperty(f.doc(), "og:image").isBlank()) {
            missing.add("og:image");
        }
        if (missing.isEmpty()) {
            out.add(sf("open-graph", SeoCategory.SOCIAL, "Open Graph tags", Severity.PASSED,
                    "Open Graph tags (og:title, og:description, og:image) are present.", null, null,
                    "3 of 3", "og:title, og:description, og:image", 2));
        } else if (missing.size() == 3) {
            out.add(sf("open-graph", SeoCategory.SOCIAL, "Open Graph tags", Severity.WARNING,
                    "No Open Graph tags were found.",
                    "Open Graph tags control how links appear when shared on social platforms.",
                    "Add og:title, og:description and og:image for richer social previews.",
                    "0 of 3", "og:title, og:description, og:image", 2));
        } else {
            out.add(sf("open-graph", SeoCategory.SOCIAL, "Open Graph tags", Severity.WARNING,
                    "Open Graph tags missing: " + String.join(", ", missing) + ".",
                    "Missing Open Graph tags produce incomplete or unpredictable social previews.",
                    "Add the missing Open Graph tags.", String.join(", ", missing),
                    "og:title, og:description, og:image", 2));
        }
        socialTag(out, f, "og-title", "og:title", "property", Severity.WARNING);
        socialTag(out, f, "og-description", "og:description", "property", Severity.WARNING);
        socialTag(out, f, "og-image", "og:image", "property", Severity.WARNING);
        socialTag(out, f, "og-url", "og:url", "property", Severity.INFO);
        socialTag(out, f, "og-type", "og:type", "property", Severity.INFO);
        socialTag(out, f, "og-site-name", "og:site_name", "property", Severity.INFO);
        socialTag(out, f, "og-locale", "og:locale", "property", Severity.INFO);
        socialTag(out, f, "twitter-card", "twitter:card", "name", Severity.INFO);
        socialTag(out, f, "twitter-title", "twitter:title", "name", Severity.INFO);
        socialTag(out, f, "twitter-description", "twitter:description", "name", Severity.INFO);
        socialTag(out, f, "twitter-image", "twitter:image", "name", Severity.INFO);
        socialTag(out, f, "twitter-site", "twitter:site", "name", Severity.INFO);
        String ogUrl = metaProperty(f.doc(), "og:url");
        boolean same = ogUrl.isBlank() || sameUrl(ogUrl, f.finalUrl());
        out.add(sf("social-url-match", SeoCategory.SOCIAL, "Social URL consistency",
                same ? Severity.PASSED : Severity.INFO,
                same ? "og:url matches the final URL or is absent."
                        : "og:url differs from the final URL.",
                same ? null : "A mismatched social URL can send users to a different or non-canonical page.",
                same ? null : "Set og:url to the canonical URL.", ogUrl, "canonical URL", 1,
                ogUrl.isBlank() ? List.of() : List.of(ogUrl)));
        String ogImage = metaProperty(f.doc(), "og:image");
        String ogImageAlt = metaProperty(f.doc(), "og:image:alt");
        out.add(sf("social-image-alt", SeoCategory.SOCIAL, "Social image alt text",
                ogImage.isBlank() ? Severity.UNAVAILABLE : ogImageAlt.isBlank() ? Severity.INFO : Severity.PASSED,
                ogImage.isBlank() ? "No og:image exists, so alt text cannot be checked."
                        : ogImageAlt.isBlank() ? "og:image has no og:image:alt."
                        : "og:image:alt is present.",
                ogImage.isBlank() || !ogImageAlt.isBlank() ? null
                        : "Alt text makes social images accessible to screen-reader users.",
                ogImage.isBlank() || !ogImageAlt.isBlank() ? null : "Add og:image:alt.",
                ogImageAlt, "og:image:alt", 1));
        out.add(sf("social-image-dimensions", SeoCategory.SOCIAL, "Social image dimensions", Severity.UNAVAILABLE,
                "Social image dimensions require fetching and decoding the image.",
                "Images below the recommended size may be cropped or shown as a small thumbnail.",
                "Verify the social image is at least 1200×630 pixels.",
                "not checked", "1200×630 or larger", 1));
        return out;
    }

    private void socialTag(List<SeoFinding> out, Facts f, String id, String tag, String attribute,
                           Severity missingSeverity) {
        String value = "property".equals(attribute) ? metaProperty(f.doc(), tag) : metaContent(f.doc(), tag);
        if (value.isBlank()) {
            out.add(sf(id, SeoCategory.SOCIAL, tag + " tag", missingSeverity,
                    tag + " is not declared.", "Social tags influence previews when the URL is shared.",
                    "Add <meta " + attribute + "=\"" + tag + "\" content=\"...\">.", null, tag, 1));
        } else {
            out.add(sf(id, SeoCategory.SOCIAL, tag + " tag", Severity.PASSED,
                    tag + " is present: " + truncate(value, 120) + ".", null, null, value, tag, 1));
        }
    }

    /* ------------------------------------------------------------------ */
    /* Structured data                                                     */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> structuredDataFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        StructuredDataInfo sd = f.structuredData();
        boolean present = !sd.scripts().isEmpty();
        if (present) {
            String types = sd.types().isEmpty() ? "the detected @type values could not be parsed"
                    : "detected @type values: " + String.join(", ", sd.types());
            out.add(sf("structured-data", SeoCategory.STRUCTURED_DATA, "Structured data", Severity.PASSED,
                    "JSON-LD structured data was found (" + types + ").", null, null, types, "valid JSON-LD", 3));
        } else {
            out.add(sf("structured-data", SeoCategory.STRUCTURED_DATA, "Structured data", Severity.WARNING,
                    "No JSON-LD structured data was found.",
                    "Structured data helps search engines understand entities and can enable rich results.",
                    "Add JSON-LD structured data describing the page.", null, "valid JSON-LD", 3));
        }
        if (!present) {
            out.add(sf("jsonld-syntax", SeoCategory.STRUCTURED_DATA, "JSON-LD syntax", Severity.UNAVAILABLE,
                    "No JSON-LD blocks exist, so syntax cannot be validated.",
                    "Malformed JSON-LD is ignored and can silently remove rich-result eligibility.",
                    "Add a JSON-LD block and validate it.", "not checked", "valid JSON", 3));
        } else if (sd.invalid() == 0) {
            out.add(sf("jsonld-syntax", SeoCategory.STRUCTURED_DATA, "JSON-LD syntax", Severity.PASSED,
                    "All " + sd.nodes().size() + " JSON-LD block(s) parsed successfully.", null, null,
                    "valid", "valid JSON", 3));
        } else {
            out.add(sf("jsonld-syntax", SeoCategory.STRUCTURED_DATA, "JSON-LD syntax", Severity.WARNING,
                    sd.invalid() + " JSON-LD block(s) could not be parsed.",
                    "A malformed block is ignored as a whole, so all its entities are lost.",
                    "Fix the JSON syntax and re-test with a structured-data validator.",
                    "invalid", "valid JSON", 3, sd.invalidSnippets()));
        }
        boolean hasContext = hasContext(sd.nodes());
        out.add(sf("jsonld-context", SeoCategory.STRUCTURED_DATA, "JSON-LD @context",
                !present ? Severity.UNAVAILABLE : hasContext ? Severity.PASSED : Severity.WARNING,
                !present ? "No JSON-LD exists, so @context cannot be checked."
                        : hasContext ? "Every parsed JSON-LD block declares @context."
                        : "At least one JSON-LD block has no @context.",
                hasContext ? null : "Without @context, consumers cannot interpret the vocabulary.",
                hasContext ? null : "Add \"@context\": \"https://schema.org\".",
                hasContext ? "schema.org" : "missing", "https://schema.org", 2));
        boolean hasType = !sd.types().isEmpty();
        out.add(sf("jsonld-type", SeoCategory.STRUCTURED_DATA, "JSON-LD @type",
                !present ? Severity.UNAVAILABLE : hasType ? Severity.PASSED : Severity.WARNING,
                !present ? "No JSON-LD exists, so @type cannot be checked."
                        : hasType ? "JSON-LD @type values: " + String.join(", ", sd.types()) + "."
                        : "JSON-LD is present but no @type could be parsed.",
                hasType ? null : "Entities without @type are not understood by rich-result consumers.",
                hasType ? null : "Add a schema.org @type such as Article, Product or WebPage.",
                String.join(", ", sd.types()), "schema.org @type", 3));
        out.add(sf("jsonld-count", SeoCategory.STRUCTURED_DATA, "JSON-LD block count",
                !present ? Severity.UNAVAILABLE : sd.scripts().size() <= 5 ? Severity.PASSED : Severity.INFO,
                !present ? "No JSON-LD blocks exist."
                        : sd.scripts().size() + " JSON-LD block(s) were found.",
                sd.scripts().size() > 5 ? "Many blocks are harder to maintain and can duplicate entities." : null,
                sd.scripts().size() > 5 ? "Consolidate related entities into a single @graph." : null,
                String.valueOf(sd.scripts().size()), "<= 5 blocks", 1));
        List<String> duplicateTypes = sd.types().stream()
                .filter(type -> sd.types().stream().filter(type::equals).count() > 1).distinct().toList();
        out.add(sf("jsonld-duplicate", SeoCategory.STRUCTURED_DATA, "Duplicate JSON-LD types",
                !present ? Severity.UNAVAILABLE : duplicateTypes.isEmpty() ? Severity.PASSED : Severity.INFO,
                !present ? "No JSON-LD exists."
                        : duplicateTypes.isEmpty() ? "No duplicate schema types were found."
                        : "Duplicate schema types: " + String.join(", ", duplicateTypes) + ".",
                duplicateTypes.isEmpty() ? null : "Duplicate entities can contradict each other.",
                duplicateTypes.isEmpty() ? null : "Merge duplicate entities or distinguish them with @id.",
                String.join(", ", duplicateTypes), "unique entity types", 1, duplicateTypes));
        for (String type : List.of("Article", "Product", "FAQPage", "BreadcrumbList", "Organization", "WebSite")) {
            String id = "jsonld-" + type.toLowerCase(Locale.ROOT).replace("page", "").replace("list", "")
                    .replace("organization", "organization").replace("website", "website");
            boolean found = sd.types().stream().anyMatch(value -> value.equalsIgnoreCase(type));
            boolean relevant = switch (type) {
                case "Article" -> true;
                case "Product" -> f.doc().select("[itemtype*=Product], [class*=product], [id*=product]").size() > 0;
                case "FAQPage" -> f.doc().select("details, [class*=faq], [id*=faq]").size() > 0;
                case "BreadcrumbList" -> f.doc().select("[aria-label*=breadcrumb i], .breadcrumb, .breadcrumbs").size() > 0;
                case "Organization", "WebSite" -> true;
                default -> false;
            };
            if (found) {
                out.add(sf(id, SeoCategory.STRUCTURED_DATA, type + " schema", Severity.PASSED,
                        type + " structured data is present.", null, null, "present", type, 2));
            } else if (!relevant && !present) {
                out.add(sf(id, SeoCategory.STRUCTURED_DATA, type + " schema", Severity.UNAVAILABLE,
                        "No JSON-LD exists, so " + type + " schema cannot be checked.",
                        type + " markup can improve entity understanding and eligibility.",
                        "Add " + type + " JSON-LD when it matches the page.", "not checked", type, 1));
            } else {
                out.add(sf(id, SeoCategory.STRUCTURED_DATA, type + " schema", Severity.INFO,
                        "No " + type + " schema was found.",
                        type + " markup can improve entity understanding when it matches the page.",
                        "Add " + type + " JSON-LD only when the page genuinely represents that entity.",
                        "missing", type, 1));
            }
        }
        boolean absoluteUrl = sd.nodes().stream().anyMatch(node -> containsAbsoluteUrl(node));
        out.add(sf("jsonld-url-absolute", SeoCategory.STRUCTURED_DATA, "Structured data URLs",
                !present ? Severity.UNAVAILABLE : absoluteUrl ? Severity.PASSED : Severity.INFO,
                !present ? "No JSON-LD exists, so structured-data URLs cannot be checked."
                        : absoluteUrl ? "At least one structured-data URL is absolute."
                        : "No absolute URL was found in structured data.",
                !present || absoluteUrl ? null : "Relative URLs in JSON-LD can be resolved differently by consumers.",
                !present || absoluteUrl ? null : "Use absolute https URLs for url, image and @id values.",
                absoluteUrl ? "absolute" : "none", "absolute URLs", 1));
        boolean dateFound = sd.nodes().stream().anyMatch(node -> node.toString().contains("dateModified")
                || node.toString().contains("datePublished"));
        out.add(sf("jsonld-date", SeoCategory.STRUCTURED_DATA, "Structured data dates",
                !present ? Severity.UNAVAILABLE : dateFound ? Severity.PASSED : Severity.INFO,
                !present ? "No JSON-LD exists, so dates cannot be checked."
                        : dateFound ? "Structured data includes a publish or modified date."
                        : "No datePublished or dateModified value was found.",
                !present || dateFound ? null : "Dates help search engines judge freshness and can enable date snippets.",
                !present || dateFound ? null : "Add datePublished and dateModified where relevant.",
                dateFound ? "present" : "missing", "optional dates", 1));
        int microdata = f.doc().select("[itemscope][itemtype]").size();
        out.add(sf("microdata", SeoCategory.STRUCTURED_DATA, "Microdata",
                microdata == 0 ? Severity.INFO : Severity.PASSED,
                microdata == 0 ? "No microdata itemscope markup was found."
                        : microdata + " microdata item(s) were found.",
                microdata == 0 ? "JSON-LD is preferred, so microdata is optional." : null,
                microdata == 0 ? null : "Keep a single structured-data format where possible.",
                String.valueOf(microdata), "optional microdata", 1));
        int rdf = f.doc().select("[typeof]").size();
        out.add(sf("rdf", SeoCategory.STRUCTURED_DATA, "RDFa",
                rdf == 0 ? Severity.INFO : Severity.PASSED,
                rdf == 0 ? "No RDFa typeof attributes were found." : rdf + " RDFa element(s) were found.",
                rdf == 0 ? "RDFa is optional when JSON-LD is used." : null,
                rdf == 0 ? null : "Keep entity definitions consistent across formats.",
                String.valueOf(rdf), "optional RDFa", 1));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Performance and resources                                           */
    /* ------------------------------------------------------------------ */

    private List<SeoFinding> performanceFindings(Facts f) {
        List<SeoFinding> out = new ArrayList<>();
        long bytes = f.html().getBytes(StandardCharsets.UTF_8).length;
        String sizeLabel = bytes >= 1024 ? (bytes / 1024) + " KB" : bytes + " bytes";
        String note = bytes >= 2L * 1024L * 1024L ? " (truncated at the 2 MB download cap)" : "";
        if (bytes <= PAGE_SIZE_WARN_BYTES) {
            out.add(sf("page-size", SeoCategory.PERFORMANCE, "Page size", Severity.PASSED,
                    "Page weight is " + sizeLabel + note + ".", null, null, String.valueOf(bytes),
                    "<= 524288 bytes", 2));
        } else {
            out.add(sf("page-size", SeoCategory.PERFORMANCE, "Page size", Severity.WARNING,
                    "Page weight is " + sizeLabel + note + ", which is larger than 512 KB.",
                    "Large HTML documents take longer to download, parse and render.",
                    "Compress and defer assets to reduce page weight.", String.valueOf(bytes),
                    "<= 524288 bytes", 2));
        }
        int hops = f.page().redirects() == null ? 0 : f.page().redirects().size();
        out.add(sf("fetch-time", SeoCategory.PERFORMANCE, "Loading signal", Severity.INFO,
                "The raw HTML was fetched in " + f.page().elapsedMs() + " ms across " + (hops + 1)
                        + " HTTP request(s).", null, null, f.page().elapsedMs() + " ms", null,
                SeoFinding.SOURCE_HTTP, 1));
        out.add(sf("html-size", SeoCategory.PERFORMANCE, "HTML document size",
                f.html().length() <= 100_000 ? Severity.PASSED : Severity.INFO,
                "The HTML document is " + f.html().length() + " characters.",
                f.html().length() > 100_000 ? "Very large HTML can slow parsing and increase transfer cost." : null,
                f.html().length() > 100_000 ? "Move inline data to JSON endpoints and remove unused markup." : null,
                String.valueOf(f.html().length()), "<= 100000 characters", 1));
        Elements scripts = f.doc().select("script[src]");
        Elements styles = f.doc().select("link[rel=stylesheet]");
        Elements resources = f.doc().select("script[src], link[rel=stylesheet], img[src], source[src]");
        out.add(sf("resource-count", SeoCategory.PERFORMANCE, "Resource count",
                resources.size() <= 80 ? Severity.PASSED : Severity.INFO,
                resources.size() + " static resource reference(s) were found.",
                resources.size() > 80 ? "Many resources increase connection overhead and render delay." : null,
                resources.size() > 80 ? "Bundle, defer and remove unused resources." : null,
                String.valueOf(resources.size()), "<= 80 resources", 1));
        out.add(sf("script-count", SeoCategory.PERFORMANCE, "Script count",
                scripts.size() <= 20 ? Severity.PASSED : Severity.INFO,
                scripts.size() + " external script(s) were found.",
                scripts.size() > 20 ? "Large script counts increase main-thread work and network requests." : null,
                scripts.size() > 20 ? "Remove unused scripts and bundle the rest." : null,
                String.valueOf(scripts.size()), "<= 20 scripts", 1));
        out.add(sf("stylesheet-count", SeoCategory.PERFORMANCE, "Stylesheet count",
                styles.size() <= 5 ? Severity.PASSED : Severity.INFO,
                styles.size() + " external stylesheet(s) were found.",
                styles.size() > 5 ? "Many stylesheets create render-blocking requests." : null,
                styles.size() > 5 ? "Bundle critical CSS and load the rest asynchronously." : null,
                String.valueOf(styles.size()), "<= 5 stylesheets", 1));
        out.add(sf("image-count", SeoCategory.PERFORMANCE, "Image requests",
                f.images().size() <= 30 ? Severity.PASSED : Severity.INFO,
                f.images().size() + " <img> element(s) were found.",
                f.images().size() > 30 ? "Many images can delay LCP and consume mobile bandwidth." : null,
                f.images().size() > 30 ? "Lazy-load and compress offscreen images." : null,
                String.valueOf(f.images().size()), "<= 30 images", 1));
        Elements fonts = f.doc().select("link[href*=font], link[rel=preload][as=font]");
        out.add(sf("font-count", SeoCategory.PERFORMANCE, "Web font requests",
                fonts.size() <= 4 ? Severity.PASSED : Severity.INFO,
                fonts.size() + " font reference(s) were detected in the HTML.",
                fonts.size() > 4 ? "Multiple font families and weights add network and layout cost." : null,
                fonts.size() > 4 ? "Limit font weights and use font-display: swap." : null,
                String.valueOf(fonts.size()), "<= 4 font references", 1));
        List<String> blockingCss = styles.stream().map(link -> absoluteResource(f.finalUrl(), link.attr("href")))
                .filter(url -> !url.isBlank()).limit(MAX_OFFENDERS).toList();
        out.add(sf("render-blocking-css", SeoCategory.PERFORMANCE, "Render-blocking CSS",
                blockingCss.isEmpty() ? Severity.PASSED : Severity.INFO,
                blockingCss.isEmpty() ? "No external stylesheet was found."
                        : blockingCss.size() + " stylesheet(s) can block rendering until downloaded.",
                blockingCss.isEmpty() ? null : "Render-blocking CSS delays first paint and LCP.",
                blockingCss.isEmpty() ? null : "Inline critical CSS and load non-critical styles asynchronously.",
                String.valueOf(blockingCss.size()), "minimal render-blocking CSS", 2, blockingCss));
        List<String> blockingJs = scripts.stream().filter(script -> script.attr("async").isBlank()
                        && script.attr("defer").isBlank() && !"module".equalsIgnoreCase(script.attr("type")))
                .map(script -> absoluteResource(f.finalUrl(), script.attr("src")))
                .filter(url -> !url.isBlank()).limit(MAX_OFFENDERS).toList();
        out.add(sf("render-blocking-js", SeoCategory.PERFORMANCE, "Render-blocking JavaScript",
                blockingJs.isEmpty() ? Severity.PASSED : Severity.WARNING,
                blockingJs.isEmpty() ? "No synchronous external script was found."
                        : blockingJs.size() + " script(s) are loaded without async or defer.",
                blockingJs.isEmpty() ? null : "Synchronous scripts block HTML parsing and delay rendering.",
                blockingJs.isEmpty() ? null : "Add defer or async to scripts that do not need to run immediately.",
                String.valueOf(blockingJs.size()), "0 render-blocking scripts", 3, blockingJs));
        List<String> unminifiedCss = styles.stream().map(link -> link.attr("href"))
                .filter(href -> !href.isBlank() && !href.toLowerCase(Locale.ROOT).matches(".*\\.min\\.css(\\?.*)?$"))
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("unminified-css", SeoCategory.PERFORMANCE, "CSS minification",
                unminifiedCss.isEmpty() ? Severity.PASSED : Severity.INFO,
                unminifiedCss.isEmpty() ? "Every stylesheet URL appears to be minified."
                        : unminifiedCss.size() + " stylesheet URL(s) are not marked as minified.",
                unminifiedCss.isEmpty() ? null : "Unminified CSS transfers unnecessary bytes.",
                unminifiedCss.isEmpty() ? null : "Minify CSS in the production build.",
                String.valueOf(unminifiedCss.size()), "minified CSS", 1, unminifiedCss));
        List<String> unminifiedJs = scripts.stream().map(script -> script.attr("src"))
                .filter(src -> !src.isBlank() && !src.toLowerCase(Locale.ROOT).matches(".*\\.min\\.js(\\?.*)?$"))
                .limit(MAX_OFFENDERS).toList();
        out.add(sf("unminified-js", SeoCategory.PERFORMANCE, "JavaScript minification",
                unminifiedJs.isEmpty() ? Severity.PASSED : Severity.INFO,
                unminifiedJs.isEmpty() ? "Every script URL appears to be minified."
                        : unminifiedJs.size() + " script URL(s) are not marked as minified.",
                unminifiedJs.isEmpty() ? null : "Unminified JavaScript transfers unnecessary bytes and parses slower.",
                unminifiedJs.isEmpty() ? null : "Minify JavaScript in the production build.",
                String.valueOf(unminifiedJs.size()), "minified JavaScript", 1, unminifiedJs));
        long async = scripts.stream().filter(script -> !script.attr("async").isBlank()).count();
        out.add(sf("async-scripts", SeoCategory.PERFORMANCE, "Async scripts",
                async == 0 ? Severity.INFO : Severity.PASSED,
                async + " script(s) use the async attribute.",
                async == 0 ? "Async is optional but useful for independent third-party scripts." : null,
                async == 0 ? "Use async only when execution order does not matter." : null,
                String.valueOf(async), "intentional async usage", 1));
        long defer = scripts.stream().filter(script -> !script.attr("defer").isBlank()).count();
        out.add(sf("defer-scripts", SeoCategory.PERFORMANCE, "Deferred scripts",
                defer == 0 ? Severity.INFO : Severity.PASSED,
                defer + " script(s) use the defer attribute.",
                defer == 0 ? "Defer is optional but avoids parser blocking for ordered scripts." : null,
                defer == 0 ? "Use defer for scripts that depend on the DOM." : null,
                String.valueOf(defer), "intentional defer usage", 1));
        Elements inlineScripts = f.doc().select("script:not([src])");
        out.add(sf("inline-script-count", SeoCategory.PERFORMANCE, "Inline scripts",
                inlineScripts.size() <= 8 ? Severity.PASSED : Severity.INFO,
                inlineScripts.size() + " inline script(s) were found.",
                inlineScripts.size() > 8 ? "Many inline scripts are harder to cache and can complicate CSP." : null,
                inlineScripts.size() > 8 ? "Move reusable code into cacheable external files." : null,
                String.valueOf(inlineScripts.size()), "<= 8 inline scripts", 1));
        Elements inlineStyles = f.doc().select("style");
        out.add(sf("inline-style-count", SeoCategory.PERFORMANCE, "Inline styles",
                inlineStyles.size() <= 8 ? Severity.PASSED : Severity.INFO,
                inlineStyles.size() + " <style> block(s) were found.",
                inlineStyles.size() > 8 ? "Many style blocks are harder to cache and maintain." : null,
                inlineStyles.size() > 8 ? "Move shared styles into an external stylesheet." : null,
                String.valueOf(inlineStyles.size()), "<= 8 style blocks", 1));
        long styleAttrs = f.doc().select("[style]").size();
        out.add(sf("style-attributes", SeoCategory.PERFORMANCE, "Inline style attributes",
                styleAttrs == 0 ? Severity.PASSED : Severity.INFO,
                styleAttrs + " element(s) use a style attribute.",
                styleAttrs == 0 ? null : "Inline styles are harder to cache and override consistently.",
                styleAttrs == 0 ? null : "Move reusable styles into CSS classes.",
                String.valueOf(styleAttrs), "0 inline styles", 1));
        List<String> preconnect = f.doc().select("link[rel=preconnect]").stream()
                .map(link -> link.attr("href")).limit(MAX_OFFENDERS).toList();
        out.add(sf("preconnect", SeoCategory.PERFORMANCE, "Preconnect hints",
                preconnect.isEmpty() ? Severity.INFO : Severity.PASSED,
                preconnect.isEmpty() ? "No preconnect hints were found."
                        : preconnect.size() + " preconnect hint(s) were found.",
                preconnect.isEmpty() ? "Preconnect is optional and useful for critical third-party origins." : null,
                preconnect.isEmpty() ? "Preconnect only to origins you actually need early." : null,
                String.valueOf(preconnect.size()), "intentional preconnects", 1, preconnect));
        List<String> dns = f.doc().select("link[rel=dns-prefetch]").stream()
                .map(link -> link.attr("href")).limit(MAX_OFFENDERS).toList();
        out.add(sf("dns-prefetch", SeoCategory.PERFORMANCE, "DNS prefetch hints",
                dns.isEmpty() ? Severity.INFO : Severity.PASSED,
                dns.isEmpty() ? "No dns-prefetch hints were found."
                        : dns.size() + " dns-prefetch hint(s) were found.",
                dns.isEmpty() ? "DNS prefetch is optional and useful for third-party origins." : null,
                dns.isEmpty() ? "Use dns-prefetch for lightweight third-party origins." : null,
                String.valueOf(dns.size()), "intentional dns-prefetch", 1, dns));
        List<String> preload = f.doc().select("link[rel=preload]").stream()
                .map(link -> link.attr("href")).limit(MAX_OFFENDERS).toList();
        out.add(sf("preload", SeoCategory.PERFORMANCE, "Preload hints",
                preload.isEmpty() ? Severity.INFO : Severity.PASSED,
                preload.isEmpty() ? "No preload hints were found."
                        : preload.size() + " preload hint(s) were found.",
                preload.isEmpty() ? "Preload is optional and can help critical fonts, images or scripts." : null,
                preload.isEmpty() ? "Preload only critical resources and avoid overfetching." : null,
                String.valueOf(preload.size()), "intentional preloads", 1, preload));
        Element manifest = f.doc().selectFirst("link[rel=manifest]");
        out.add(sf("manifest", SeoCategory.PERFORMANCE, "Web app manifest",
                manifest == null ? Severity.INFO : Severity.PASSED,
                manifest == null ? "No web app manifest is linked."
                        : "A web app manifest is linked: " + manifest.attr("href") + ".",
                manifest == null ? "A manifest is optional for SEO but useful for installable experiences." : null,
                manifest == null ? "Add a manifest only if the site has a PWA experience." : null,
                manifest == null ? null : manifest.attr("href"), "optional manifest", 1));
        Element favicon = f.doc().selectFirst("link[rel~=(?i)icon]");
        out.add(sf("favicon", SeoCategory.PERFORMANCE, "Favicon",
                favicon == null ? Severity.INFO : Severity.PASSED,
                favicon == null ? "No favicon link was found."
                        : "A favicon is linked: " + favicon.attr("href") + ".",
                favicon == null ? "A favicon is optional but improves brand recognition in tabs and results." : null,
                favicon == null ? "Add a favicon and apple-touch-icon." : null,
                favicon == null ? null : favicon.attr("href"), "optional favicon", 1));
        Element appleIcon = f.doc().selectFirst("link[rel~=(?i)apple-touch-icon]");
        out.add(sf("apple-touch-icon", SeoCategory.PERFORMANCE, "Apple touch icon",
                appleIcon == null ? Severity.INFO : Severity.PASSED,
                appleIcon == null ? "No apple-touch-icon is linked."
                        : "An apple-touch-icon is linked: " + appleIcon.attr("href") + ".",
                appleIcon == null ? "An apple touch icon is optional and improves saved-to-home-screen appearance." : null,
                appleIcon == null ? "Add a 180×180 apple-touch-icon." : null,
                appleIcon == null ? null : appleIcon.attr("href"), "optional touch icon", 1));
        List<String> thirdParties = new ArrayList<>();
        for (Element resource : f.doc().select("[src], link[href]")) {
            String url = resource.hasAttr("src") ? absoluteResource(f.finalUrl(), resource.attr("src"))
                    : absoluteResource(f.finalUrl(), resource.attr("href"));
            if (url.isBlank()) {
                continue;
            }
            String host = normalizedHost(url);
            if (!host.isBlank() && !host.equals(normalizedHost(f.finalUrl()))
                    && !THIRD_PARTY_IGNORE.contains(host)) {
                addLimited(thirdParties, host);
            }
        }
        out.add(sf("third-party-domains", SeoCategory.PERFORMANCE, "Third-party domains",
                thirdParties.size() <= 5 ? Severity.PASSED : Severity.INFO,
                thirdParties.size() + " third-party domain(s) were found.",
                thirdParties.size() > 5 ? "Each third-party origin adds DNS, TLS and connection overhead." : null,
                thirdParties.size() > 5 ? "Audit third-party tags and remove those that do not add value." : null,
                String.valueOf(thirdParties.size()), "<= 5 third-party domains", 1, thirdParties));
        out.add(sf("external-scripts", SeoCategory.PERFORMANCE, "Third-party scripts",
                scripts.size() <= 10 ? Severity.PASSED : Severity.INFO,
                scripts.size() + " external script(s) were found.",
                scripts.size() > 10 ? "Many external scripts increase the risk of slow or blocked third parties." : null,
                scripts.size() > 10 ? "Remove unused tags and load non-critical scripts after interaction." : null,
                String.valueOf(scripts.size()), "<= 10 external scripts", 1));
        String encoding = header(f.headers(), "content-encoding");
        boolean compression = !encoding.isBlank() && !"identity".equalsIgnoreCase(encoding);
        out.add(sf("compression", SeoCategory.PERFORMANCE, "Compression",
                compression ? Severity.PASSED : Severity.WARNING,
                compression ? "The response is compressed with " + encoding + "."
                        : "The response does not advertise gzip or Brotli compression.",
                compression ? null : "Uncompressed HTML transfers substantially more bytes.",
                compression ? null : "Enable gzip or Brotli for HTML responses.", encoding.isBlank() ? null : encoding,
                "gzip or br", 2));
        return out;
    }

    /* ------------------------------------------------------------------ */
    /* Extraction helpers                                                  */
    /* ------------------------------------------------------------------ */

    private LinkInfo inspectLinks(Elements anchors, String baseUri) {
        String pageHost = normalizedHost(baseUri);
        int internal = 0;
        int external = 0;
        List<String> internalHrefs = new ArrayList<>();
        List<String> externalHrefs = new ArrayList<>();
        List<String> allHrefs = new ArrayList<>();
        Set<String> seenInternal = new LinkedHashSet<>();
        for (Element anchor : anchors) {
            String absolute = anchor.absUrl("href");
            if (absolute.isBlank()) {
                continue;
            }
            URI uri = uriOf(absolute);
            if (uri == null || uri.getScheme() == null
                    || !(uri.getScheme().equalsIgnoreCase("http") || uri.getScheme().equalsIgnoreCase("https"))) {
                continue;
            }
            String host = normalizedHost(absolute);
            if (host.isBlank()) {
                continue;
            }
            addLimited(allHrefs, absolute);
            if (host.equals(pageHost)) {
                internal++;
                if (seenInternal.add(absolute)) {
                    addLimited(internalHrefs, absolute);
                }
            } else {
                external++;
                addLimited(externalHrefs, absolute);
            }
        }
        List<FetchedLink> broken = new ArrayList<>();
        List<FetchedLink> unreachable = new ArrayList<>();
        int limit = Math.max(0, properties.audit().maxBrokenLinks());
        int checked = 0;
        for (String href : internalHrefs) {
            if (checked >= limit) {
                break;
            }
            checked++;
            PageFetcher.LinkCheckResult result = pageFetcher.checkLink(href, baseUri);
            if (result == null || result.status() == null) {
                addLimited(unreachable, new FetchedLink(href, null,
                        result == null ? "no response" : result.reason()));
            } else if (result.status() >= 400 && result.status() != 405 && result.status() != 501) {
                addLimited(broken, new FetchedLink(href, result.status(), result.reason()));
            }
        }
        return new LinkInfo(internal, external, anchors.size(), List.copyOf(internalHrefs),
                List.copyOf(externalHrefs), List.copyOf(allHrefs), List.copyOf(broken), List.copyOf(unreachable));
    }

    private StructuredDataInfo inspectStructuredData(Document doc) {
        Elements scripts = doc.select("script[type=application/ld+json]");
        List<JsonNode> nodes = new ArrayList<>();
        Set<String> types = new LinkedHashSet<>();
        int invalid = 0;
        List<String> invalidSnippets = new ArrayList<>();
        for (Element script : scripts) {
            String text = script.data().isBlank() ? script.html() : script.data();
            if (text.isBlank()) {
                invalid++;
                addLimited(invalidSnippets, "<script type=application/ld+json> (empty)");
                continue;
            }
            try {
                JsonNode node = mapper.readTree(text);
                nodes.add(node);
                collectTypes(node, types);
            } catch (JsonProcessingException e) {
                invalid++;
                addLimited(invalidSnippets, "<script type=application/ld+json> " + truncate(text, 120));
            }
        }
        return new StructuredDataInfo(scripts, List.copyOf(nodes), List.copyOf(types), invalid,
                List.copyOf(invalidSnippets), !doc.select("[itemscope][itemtype]").isEmpty(),
                !doc.select("[typeof]").isEmpty());
    }

    private void collectTypes(JsonNode node, Set<String> types) {
        if (node == null) {
            return;
        }
        if (node.isArray()) {
            node.forEach(child -> collectTypes(child, types));
            return;
        }
        if (!node.isObject()) {
            return;
        }
        JsonNode type = node.get("@type");
        if (type != null) {
            if (type.isArray()) {
                type.forEach(value -> {
                    if (value.isTextual()) {
                        types.add(value.asText());
                    }
                });
            } else if (type.isTextual()) {
                types.add(type.asText());
            }
        }
        collectTypes(node.get("@graph"), types);
        node.forEach(child -> {
            if (child.isObject() || child.isArray()) {
                collectTypes(child, types);
            }
        });
    }

    private boolean hasContext(List<JsonNode> nodes) {
        return nodes.stream().allMatch(node -> containsField(node, "@context"));
    }

    private boolean containsField(JsonNode node, String field) {
        if (node == null) {
            return false;
        }
        if (node.isObject()) {
            if (node.has(field)) {
                return true;
            }
            var fields = node.fields();
            while (fields.hasNext()) {
                if (containsField(fields.next().getValue(), field)) {
                    return true;
                }
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                if (containsField(child, field)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean containsAbsoluteUrl(JsonNode node) {
        if (node == null) {
            return false;
        }
        if (node.isTextual()) {
            return node.asText().matches("(?i)^https?://.+");
        }
        if (node.isObject() || node.isArray()) {
            for (JsonNode child : node) {
                if (containsAbsoluteUrl(child)) {
                    return true;
                }
            }
        }
        return false;
    }

    private PageFetcher.TextResource fetchRobots(String origin) {
        if (origin == null || origin.isBlank()) {
            return null;
        }
        try {
            return pageFetcher.fetchText(origin + "/robots.txt");
        } catch (RuntimeException e) {
            return null;
        }
    }

    private Integer probeSitemap(String sitemapUrl) {
        if (sitemapUrl == null || sitemapUrl.isBlank()) {
            return null;
        }
        try {
            PageFetcher.LinkCheckResult result = pageFetcher.checkLink(sitemapUrl, sitemapUrl);
            return result == null ? null : result.status();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String sitemapUrl(String origin, PageFetcher.TextResource robots) {
        if (robots != null && robots.body() != null) {
            Matcher matcher = LOCATION.matcher(robots.body());
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return origin == null || origin.isBlank() ? "" : origin + "/sitemap.xml";
    }

    private static boolean robotsAllows(String robots, String path) {
        return RobotsPolicy.parse(robots).evaluate("Googlebot", path).allowed();
    }

    private static int headingOrderSkips(List<Integer> levels) {
        int skips = 0;
        int previous = 0;
        for (int level : levels) {
            if (previous != 0 && level > previous + 1) {
                skips++;
            }
            previous = level;
        }
        return skips;
    }

    private static List<String> mixedContent(Document doc, String baseUrl) {
        List<String> mixed = new ArrayList<>();
        if (baseUrl == null || !baseUrl.toLowerCase(Locale.ROOT).startsWith("https://")) {
            return mixed;
        }
        for (Element element : doc.select("[src], [href], form[action]")) {
            String attribute = element.hasAttr("src") ? "src"
                    : element.hasAttr("href") ? "href" : "action";
            String value = element.attr(attribute).trim();
            if (value.toLowerCase(Locale.ROOT).startsWith("http://")) {
                addLimited(mixed, value);
            }
        }
        return mixed;
    }

    private static List<String> terms(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return Arrays.stream(text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9\\s-]", " ")
                        .split("\\s+"))
                .filter(value -> value.length() > 3)
                .filter(value -> !Set.of("this", "that", "with", "from", "have", "your", "their", "about",
                        "into", "more", "will", "what", "when", "where", "which", "there", "these", "those",
                        "page", "example", "main", "heading").contains(value))
                .distinct().limit(30).toList();
    }

    private static int countSentences(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        int count = 0;
        for (String sentence : text.split("[.!?]+")) {
            if (!sentence.trim().isBlank()) {
                count++;
            }
        }
        return count;
    }

    private static double readabilityScore(int words, int sentences) {
        if (words == 0 || sentences == 0) {
            return 0;
        }
        double wordsPerSentence = (double) words / sentences;
        return Math.max(0, Math.min(100, 206.835 - 1.015 * wordsPerSentence - 84.6 * 1.5));
    }

    private static int wordCount(String text) {
        return text == null || text.isBlank() ? 0 : text.trim().split("\\s+").length;
    }

    private static boolean isInternal(Element anchor, String baseUrl) {
        String href = anchor.absUrl("href");
        return !href.isBlank() && normalizedHost(href).equals(normalizedHost(baseUrl));
    }

    private static boolean sameUrl(String left, String right) {
        return normalizeForCompare(left).equals(normalizeForCompare(right));
    }

    private static String normalizeForCompare(String url) {
        if (url == null) {
            return "";
        }
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return url.trim().toLowerCase(Locale.ROOT).replaceAll("/+$", "");
            }
            String path = uri.getRawPath() == null || uri.getRawPath().isBlank() ? "/" : uri.getRawPath();
            path = path.replaceAll("/+$", "");
            if (path.isBlank()) {
                path = "/";
            }
            return (uri.getScheme() + "://" + uri.getHost() + path).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return url.trim().toLowerCase(Locale.ROOT).replaceAll("/+$", "");
        }
    }

    private static String slashSignature(String url) {
        if (url == null) {
            return "";
        }
        try {
            String path = URI.create(url).getRawPath();
            return path != null && path.endsWith("/") ? "slash" : "no-slash";
        } catch (IllegalArgumentException e) {
            return "unknown";
        }
    }

    static String normalizedHost(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return "";
            }
            String value = host.toLowerCase(Locale.ROOT);
            return value.startsWith("www.") ? value.substring(4) : value;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    private static String originOf(URI uri) {
        if (uri == null || uri.getScheme() == null || uri.getHost() == null) {
            return "";
        }
        int port = uri.getPort();
        boolean defaultPort = ("https".equalsIgnoreCase(uri.getScheme()) && port == 443)
                || ("http".equalsIgnoreCase(uri.getScheme()) && port == 80);
        return uri.getScheme() + "://" + uri.getHost() + (port > 0 && !defaultPort ? ":" + port : "");
    }

    private static String pathOf(URI uri) {
        if (uri == null || uri.getRawPath() == null || uri.getRawPath().isBlank()) {
            return "/";
        }
        return uri.getRawPath();
    }

    private static String absoluteResource(String baseUrl, String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        try {
            return URI.create(baseUrl).resolve(value).toString();
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    private static String canonical(Document doc) {
        Element element = doc.selectFirst("link[rel=canonical]");
        if (element == null) {
            return "";
        }
        String absolute = element.absUrl("href");
        return absolute.isBlank() ? element.attr("href").trim() : absolute;
    }

    private static String metaContent(Document doc, String name) {
        return metaContent(doc, name, "name");
    }

    private static String metaProperty(Document doc, String name) {
        return metaContent(doc, name, "property");
    }

    private static String metaContent(Document doc, String name, String attribute) {
        for (Element meta : doc.select("meta[" + attribute + "]")) {
            String key = meta.attr(attribute);
            if (key != null && key.equalsIgnoreCase(name)) {
                return meta.attr("content").trim();
            }
        }
        return "";
    }

    private static List<String> metaContents(Document doc, String name) {
        List<String> values = new ArrayList<>();
        for (Element meta : doc.select("meta[name]")) {
            if (meta.attr("name").equalsIgnoreCase(name)) {
                values.add(meta.attr("content").trim());
            }
        }
        return values;
    }

    private static String charsetMeta(Document doc) {
        Element charset = doc.selectFirst("meta[charset]");
        if (charset != null) {
            return charset.attr("charset").trim();
        }
        Element httpEquiv = doc.selectFirst("meta[http-equiv~=(?i)content-type]");
        if (httpEquiv != null) {
            Matcher matcher = Pattern.compile("(?i)charset=\\s*\"?([^;\\s\"]+)").matcher(httpEquiv.attr("content"));
            if (matcher.find()) {
                return matcher.group(1);
            }
        }
        return "";
    }

    private static String firstAttr(Document doc, String selector, String attribute) {
        Element element = doc.selectFirst(selector);
        if (element == null) {
            return "";
        }
        String absolute = element.absUrl(attribute);
        return absolute.isBlank() ? element.attr(attribute).trim() : absolute;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static String header(Map<String, String> headers, String name) {
        return headers == null ? "" : headers.getOrDefault(name.toLowerCase(Locale.ROOT), "");
    }

    private static URI uriOf(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            return URI.create(url);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Charset charsetOf(String charset) {
        if (charset == null || charset.isBlank()) {
            return StandardCharsets.UTF_8;
        }
        try {
            return Charset.forName(charset);
        } catch (RuntimeException e) {
            return StandardCharsets.UTF_8;
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max) + "…";
    }

    private static List<String> limit(List<String> values) {
        return values.stream().limit(MAX_OFFENDERS).toList();
    }

    private static void addLimited(List<String> values, String value) {
        if (values.size() < MAX_OFFENDERS && value != null && !value.isBlank() && !values.contains(value)) {
            values.add(value);
        }
    }

    private static void addLimited(List<FetchedLink> values, FetchedLink value) {
        if (values.size() < MAX_OFFENDERS && value != null
                && values.stream().noneMatch(existing -> existing.url().equals(value.url()))) {
            values.add(value);
        }
    }

    private static SeoFinding sf(String id, SeoCategory category, String label, Severity severity,
                                 String message, String why, String recommendation, String actual,
                                 String expected, int weight) {
        return sf(id, category, label, severity, message, why, recommendation, actual, expected, weight, List.of());
    }

    private static SeoFinding sf(String id, SeoCategory category, String label, Severity severity,
                                 String message, String why, String recommendation, String actual,
                                 String expected, int weight, List<String> affected) {
        return new SeoFinding(id, category.key(), label, severity, message, recommendation, actual, expected,
                SeoFinding.SOURCE_STATIC_HTML, SeoFinding.REQUIRES_NONE, weight, why, affected);
    }

    private static SeoFinding sf(String id, SeoCategory category, String label, Severity severity,
                                 String message, String why, String recommendation, String actual,
                                 String expected, String source, int weight) {
        return new SeoFinding(id, category.key(), label, severity, message, recommendation, actual, expected,
                source, SeoFinding.REQUIRES_NONE, weight, why, List.of());
    }
}
