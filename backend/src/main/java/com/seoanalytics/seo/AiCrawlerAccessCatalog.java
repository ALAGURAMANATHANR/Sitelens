package com.seoanalytics.seo;

import java.net.URI;
import java.util.List;

/**
 * Evaluates the {@code robots.txt} rules that matter for AI crawlers and AI-search
 * surfaces. The result is evidence about crawl permission only; it is never presented
 * as proof that an engine cited or will cite the page.
 */
public final class AiCrawlerAccessCatalog {

    public static final String STATUS_ALLOWED = "allowed";
    public static final String STATUS_BLOCKED = "blocked";
    public static final String STATUS_UNAVAILABLE = "unavailable";

    private static final List<CrawlerSpec> CRAWLERS = List.of(
            new CrawlerSpec("chatgpt-gptbot", "GPTBot", "ChatGPT / OpenAI",
                    "OpenAI crawler used for model training and content discovery."),
            new CrawlerSpec("claude-claudebot", "ClaudeBot", "Claude / Anthropic",
                    "Anthropic crawler used for Claude model training content."),
            new CrawlerSpec("google-extended", "Google-Extended", "Gemini / Google AI",
                    "Controls Gemini and Vertex AI training/grounding. AI Overviews also depend on Googlebot."),
            new CrawlerSpec("perplexity-perplexitybot", "PerplexityBot", "Perplexity",
                    "Perplexity crawler used to index and ground answers."),
            new CrawlerSpec("perplexity-perplexity-user", "Perplexity-User", "Perplexity (user fetch)",
                    "Fetches a page when a Perplexity user asks about it."));

    private AiCrawlerAccessCatalog() {
    }

    public static List<CrawlerAccess> evaluate(PageFetcher.TextResource robots, String finalUrl) {
        String path = pathOf(finalUrl);
        return CRAWLERS.stream()
                .map(crawler -> evaluate(crawler, robots, path))
                .toList();
    }

    public static String pathOf(String url) {
        try {
            URI uri = URI.create(url == null ? "" : url);
            String path = uri.getRawPath();
            return path == null || path.isBlank() ? "/" : path;
        } catch (IllegalArgumentException e) {
            return "/";
        }
    }

    private static CrawlerAccess evaluate(CrawlerSpec crawler, PageFetcher.TextResource robots, String path) {
        if (robots == null || robots.status() == null) {
            return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                    STATUS_UNAVAILABLE, false, null,
                    "robots.txt could not be fetched, so permission is unknown.");
        }
        if (robots.status() == 404) {
            return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                    STATUS_ALLOWED, false, null,
                    "No robots.txt exists, so there is no site-wide rule blocking this crawler.");
        }
        if (robots.status() < 200 || robots.status() >= 300) {
            return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                    STATUS_UNAVAILABLE, false, null,
                    "robots.txt returned HTTP " + robots.status() + ", so permission could not be verified.");
        }

        RobotsPolicy.Decision decision = RobotsPolicy.parse(robots.body())
                .evaluate(crawler.bot(), path);
        if (!decision.allowed()) {
            return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                    STATUS_BLOCKED, decision.explicit(), decision.rule(),
                    "Blocked by robots.txt rule " + decision.rule() + " for " + path + ".");
        }
        if (decision.explicit()) {
            return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                    STATUS_ALLOWED, true, decision.rule(),
                    "Explicitly allowed by the robots.txt group for " + crawler.bot() + ".");
        }
        return new CrawlerAccess(crawler.key(), crawler.bot(), crawler.engine(), crawler.description(),
                STATUS_ALLOWED, false, decision.rule(),
                "Allowed because no matching Disallow rule applies to " + path + ".");
    }

    /** One AI crawler permission entry. */
    public record CrawlerAccess(String key, String bot, String engine, String surface,
                                String status, boolean explicit, String rule, String note) {
    }

    private record CrawlerSpec(String key, String bot, String engine, String description) {
    }
}
