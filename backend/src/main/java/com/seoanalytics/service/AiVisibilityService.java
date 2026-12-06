package com.seoanalytics.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seoanalytics.dto.AiVisibilityResponse;
import com.seoanalytics.seo.AiCrawlerAccessCatalog;
import com.seoanalytics.seo.PageFetcher;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Builds the AI visibility prompt board from evidence SiteLens can actually verify:
 * on-page brand signals and AI crawler permissions. Generative-search citations are left
 * explicitly unmeasured unless a future provider returns them.
 */
@Service
public class AiVisibilityService {

    private static final List<String> LIMITATIONS = List.of(
            "Live generative-search citations are not measured because no AI-search data provider is configured. "
                    + "The prompt board shows prompts and on-page brand evidence only.",
            "AI crawler status reflects robots.txt rules for this URL path. A robots.txt allowance does not "
                    + "guarantee crawling, indexing, a citation or a brand mention.",
            "Brand extraction and mention counts use the raw HTML returned over HTTP. Client-rendered content was "
                    + "not executed and is not included.",
            "Prompts are neutral templates derived from the brand name and page evidence, not measured search "
                    + "demand or real user questions.");

    private final PageFetcher pageFetcher;
    private final ObjectMapper objectMapper;

    public AiVisibilityService(PageFetcher pageFetcher, ObjectMapper objectMapper) {
        this.pageFetcher = pageFetcher;
        this.objectMapper = objectMapper;
    }

    public AiVisibilityResponse analyze(String url) {
        PageFetcher.FetchedPage page = pageFetcher.fetch(url);
        String html = decode(page);
        Document document = Jsoup.parse(html, page.finalUrl());

        PageFetcher.TextResource robots = fetchRobots(page.finalUrl());
        List<AiCrawlerAccessCatalog.CrawlerAccess> crawlerEvidence =
                AiCrawlerAccessCatalog.evaluate(robots, page.finalUrl());
        List<AiVisibilityResponse.CrawlerAccess> crawlers = crawlerEvidence.stream()
                .map(crawler -> new AiVisibilityResponse.CrawlerAccess(crawler.key(), crawler.bot(),
                        crawler.engine(), crawler.surface(), crawler.status(), crawler.explicit(),
                        crawler.rule(), crawler.note()))
                .toList();

        BrandEvidence brand = brandEvidence(document, page.finalUrl());
        List<AiVisibilityResponse.Signal> readinessSignals =
                readinessSignals(brand, crawlerEvidence);
        int readinessScore = readinessScore(brand, crawlerEvidence);
        long allowedCrawlers = crawlerEvidence.stream()
                .filter(crawler -> AiCrawlerAccessCatalog.STATUS_ALLOWED.equals(crawler.status()))
                .count();

        AiVisibilityResponse.Measurement measurement = new AiVisibilityResponse.Measurement(
                "unavailable",
                "No ChatGPT, Claude, Perplexity or Google AI Overviews answer/citation provider is configured.",
                List.of(
                        new AiVisibilityResponse.EngineStatus("chatgpt", "ChatGPT", "not-configured",
                                "No ChatGPT answer or citation provider is configured."),
                        new AiVisibilityResponse.EngineStatus("claude", "Claude", "not-configured",
                                "No Claude answer or citation provider is configured."),
                        new AiVisibilityResponse.EngineStatus("perplexity", "Perplexity", "not-configured",
                                "No Perplexity answer or citation provider is configured."),
                        new AiVisibilityResponse.EngineStatus("google-ai-overviews", "Google AI Overviews",
                                "not-configured",
                                "No Google AI Overviews answer or citation provider is configured.")));

        return new AiVisibilityResponse(
                page.requestedUrl(),
                page.finalUrl(),
                Instant.now(),
                new AiVisibilityResponse.Brand(brand.name(), brand.domain(), brand.source(), brand.mentions(),
                        brand.sources()),
                readinessScore,
                readinessSignals,
                crawlers,
                prompts(brand),
                measurement,
                new ArrayList<>(LIMITATIONS));
    }

    private static String decode(PageFetcher.FetchedPage page) {
        Charset charset = StandardCharsets.UTF_8;
        if (page.charset() != null && !page.charset().isBlank()) {
            try {
                charset = Charset.forName(page.charset());
            } catch (RuntimeException ignored) {
                // Fall back to UTF-8 for an unknown or malformed charset.
            }
        }
        return new String(page.body(), charset);
    }

    private PageFetcher.TextResource fetchRobots(String finalUrl) {
        try {
            URI uri = URI.create(finalUrl);
            if (uri.getScheme() == null || uri.getRawAuthority() == null) {
                return null;
            }
            return pageFetcher.fetchText(uri.getScheme() + "://" + uri.getRawAuthority() + "/robots.txt");
        } catch (RuntimeException e) {
            return null;
        }
    }

    private int readinessScore(BrandEvidence brand, List<AiCrawlerAccessCatalog.CrawlerAccess> crawlers) {
        int allowed = 0;
        for (AiCrawlerAccessCatalog.CrawlerAccess crawler : crawlers) {
            if (AiCrawlerAccessCatalog.STATUS_ALLOWED.equals(crawler.status())) {
                allowed++;
            }
        }
        int crawlerPoints = crawlers.isEmpty() ? 0 : Math.round(60f * allowed / crawlers.size());
        int signalPoints = 0;
        for (AiVisibilityResponse.Signal signal : readinessSignals(brand, crawlers)) {
            if (signal.present()) {
                signalPoints += 8;
            }
        }
        return Math.min(100, crawlerPoints + signalPoints);
    }

    private List<AiVisibilityResponse.Signal> readinessSignals(
            BrandEvidence brand, List<AiCrawlerAccessCatalog.CrawlerAccess> crawlers) {
        long allowed = crawlers.stream()
                .filter(crawler -> AiCrawlerAccessCatalog.STATUS_ALLOWED.equals(crawler.status()))
                .count();
        long blocked = crawlers.stream()
                .filter(crawler -> AiCrawlerAccessCatalog.STATUS_BLOCKED.equals(crawler.status()))
                .count();
        long unknown = crawlers.size() - allowed - blocked;
        String crawlerDetail = allowed + " allowed, " + blocked + " blocked, " + unknown + " unknown of "
                + crawlers.size() + " AI crawlers";
        return List.of(
                new AiVisibilityResponse.Signal("AI crawlers allowed", allowed == crawlers.size(),
                        crawlerDetail),
                new AiVisibilityResponse.Signal("Brand in title", brand.titleMentions() > 0,
                        brand.titleMentions() > 0 ? "The page title mentions the brand."
                                : "The page title does not mention the brand."),
                new AiVisibilityResponse.Signal("Brand in description", brand.descriptionMentions() > 0,
                        brand.descriptionMentions() > 0 ? "The meta description mentions the brand."
                                : "The meta description does not mention the brand."),
                new AiVisibilityResponse.Signal("Brand in primary heading", brand.h1Mentions() > 0,
                        brand.h1Mentions() > 0 ? "The H1 mentions the brand."
                                : "The H1 does not mention the brand."),
                new AiVisibilityResponse.Signal("Structured brand data", brand.structuredData(),
                        brand.structuredData() ? "Organization or WebSite schema declares the brand."
                                : "No Organization or WebSite schema name was found."));
    }

    private List<AiVisibilityResponse.Prompt> prompts(BrandEvidence brand) {
        List<String> signals = new ArrayList<>();
        if (brand.titleMentions() > 0) {
            signals.add("Brand appears in the page title.");
        }
        if (brand.descriptionMentions() > 0) {
            signals.add("Meta description mentions the brand.");
        }
        if (brand.h1Mentions() > 0) {
            signals.add("Primary heading mentions the brand.");
        }
        if (brand.structuredData()) {
            signals.add("Organization or WebSite structured data declares the brand.");
        }
        if (brand.mentions().body() >= 2) {
            signals.add("Brand appears repeatedly in the page body.");
        }
        if (signals.isEmpty()) {
            signals.add("No on-page brand signal was found.");
        }
        String name = brand.name();
        return List.of(
                new AiVisibilityResponse.Prompt("brand-definition", "What is " + name + "?", "Brand definition",
                        List.copyOf(signals), List.of()),
                new AiVisibilityResponse.Prompt("brand-trust", "Is " + name + " legitimate and trustworthy?",
                        "Brand trust", List.copyOf(signals), List.of()),
                new AiVisibilityResponse.Prompt("brand-comparison",
                        name + " vs alternatives: which is better?", "Brand comparison",
                        List.copyOf(signals), List.of()),
                new AiVisibilityResponse.Prompt("brand-discovery",
                        "What are the best tools like " + name + "?", "Brand discovery",
                        List.copyOf(signals), List.of()));
    }

    private BrandEvidence brandEvidence(Document document, String finalUrl) {
        String domain = hostOf(finalUrl);
        String siteName = metaContent(document, "og:site_name");
        String source = siteName != null ? "og:site_name" : null;
        if (siteName == null) {
            siteName = metaContent(document, "application-name");
            source = siteName != null ? "application-name" : null;
        }
        String structuredName = structuredDataName(document);
        boolean structuredData = structuredName != null;
        if (siteName == null && structuredName != null) {
            siteName = structuredName;
            source = "JSON-LD structured data";
        }
        String title = document.title() == null ? "" : document.title().trim();
        if (siteName == null) {
            String titleBrand = titleBrand(title);
            if (titleBrand != null) {
                siteName = titleBrand;
                source = "page title";
            }
        }
        if (siteName == null) {
            siteName = domainBrand(domain);
            source = "domain";
        }

        String description = metaContent(document, "description");
        String descriptionText = description == null ? "" : description;
        String h1 = document.selectFirst("h1") == null ? "" : document.selectFirst("h1").text();
        String headings = String.join(" ", document.select("h1, h2, h3, h4, h5, h6").eachText());
        String body = document.body() == null ? "" : document.body().text();
        int titleMentions = occurrences(title, siteName);
        int descriptionMentions = occurrences(descriptionText, siteName);
        int h1Mentions = occurrences(h1, siteName);
        int headingMentions = occurrences(headings, siteName);
        int bodyMentions = occurrences(body, siteName);
        List<String> sources = new ArrayList<>();
        if (source != null) {
            sources.add(source);
        }
        if (structuredData) {
            sources.add("Organization or WebSite schema name");
        }
        if (titleMentions > 0) {
            sources.add("page title mention");
        }
        if (descriptionMentions > 0) {
            sources.add("meta description mention");
        }
        if (h1Mentions > 0) {
            sources.add("H1 mention");
        }
        return new BrandEvidence(siteName, domain, source, titleMentions, descriptionMentions,
                h1Mentions, headingMentions, bodyMentions, structuredData, List.copyOf(sources));
    }

    private static String metaContent(Document document, String name) {
        Element element = document.selectFirst("meta[name=\"" + name + "\"], meta[property=\"" + name + "\"]");
        if (element == null) {
            return null;
        }
        String content = element.attr("content").trim();
        return content.isBlank() ? null : content;
    }

    private String structuredDataName(Document document) {
        for (Element script : document.select("script[type=application/ld+json]")) {
            String json = script.data().isBlank() ? script.html() : script.data();
            if (json.isBlank()) {
                continue;
            }
            try {
                String name = findStructuredName(objectMapper.readTree(json));
                if (name != null) {
                    return name;
                }
            } catch (com.fasterxml.jackson.core.JsonProcessingException | RuntimeException ignored) {
                // Invalid JSON-LD is common; ignore it and keep looking.
            }
        }
        return null;
    }

    private static String findStructuredName(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                String name = findStructuredName(child);
                if (name != null) {
                    return name;
                }
            }
            return null;
        }
        if (!node.isObject()) {
            return null;
        }
        String type = node.path("@type").asText("");
        String name = node.path("name").asText("").trim();
        if (!name.isBlank() && (type.contains("Organization") || type.contains("WebSite")
                || type.contains("LocalBusiness") || type.contains("Person"))) {
            return name;
        }
        for (Map.Entry<String, JsonNode> field : node.properties()) {
            String nested = findStructuredName(field.getValue());
            if (nested != null) {
                return nested;
            }
        }
        return null;
    }

    private static String titleBrand(String title) {
        if (title.isBlank()) {
            return null;
        }
        String[] parts = title.split("\\s+[|—–-]\\s+|\\s*::\\s*");
        if (parts.length < 2) {
            return null;
        }
        String last = parts[parts.length - 1].trim();
        if (last.length() >= 2 && last.length() <= 40) {
            return last;
        }
        String first = parts[0].trim();
        return first.length() >= 2 && first.length() <= 40 ? first : null;
    }

    private static String hostOf(String url) {
        try {
            String host = URI.create(url).getHost();
            return host == null ? "" : host.toLowerCase(Locale.ROOT);
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static String domainBrand(String domain) {
        if (domain == null || domain.isBlank()) {
            return "this site";
        }
        String host = domain.startsWith("www.") ? domain.substring(4) : domain;
        int dot = host.indexOf('.');
        String label = dot > 0 ? host.substring(0, dot) : host;
        if (label.isBlank()) {
            return domain;
        }
        return Character.toUpperCase(label.charAt(0)) + label.substring(1);
    }

    private static int occurrences(String text, String needle) {
        if (text == null || needle == null || text.isBlank() || needle.length() < 2) {
            return 0;
        }
        String haystack = text.toLowerCase(Locale.ROOT);
        String target = needle.toLowerCase(Locale.ROOT);
        int count = 0;
        int from = 0;
        while (from < haystack.length()) {
            int index = haystack.indexOf(target, from);
            if (index < 0) {
                break;
            }
            int end = index + target.length();
            boolean leftBoundary = index == 0 || !Character.isLetterOrDigit(haystack.charAt(index - 1));
            boolean rightBoundary = end >= haystack.length()
                    || !Character.isLetterOrDigit(haystack.charAt(end));
            if (leftBoundary && rightBoundary) {
                count++;
            }
            from = end;
        }
        return count;
    }

    private record BrandEvidence(String name, String domain, String source, int titleMentions,
                                 int descriptionMentions, int h1Mentions, int headingMentions,
                                 int bodyMentions, boolean structuredData, List<String> sources) {
        private AiVisibilityResponse.MentionCounts mentions() {
            return new AiVisibilityResponse.MentionCounts(titleMentions, descriptionMentions, h1Mentions,
                    headingMentions, bodyMentions);
        }
    }
}
