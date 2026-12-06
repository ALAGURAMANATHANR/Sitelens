# Microsoft AI — Semrush-style technical SEO audit prompt

**Target:** `https://microsoft.ai/`  
**Reference model:** [Semrush Site Audit](https://www.semrush.com/siteaudit/) conventions (public product reference only; do not scrape Semrush)  
**Last SiteLens run:** 2026-11-02 18:16 UTC  
**SiteLens audit id:** `76d9f365-07e1-4dca-837d-9aedf4bdebe0`  
**SiteLens health score:** 94/100 (1 error, 13 warnings, 74 notices, 131 passed, 22 not performed)

## Copy-paste audit prompt

```text
You are a senior technical SEO auditor. Run a reproducible, evidence-first technical SEO audit of https://microsoft.ai/ using Semrush Site Audit conventions. Do not log in, submit forms, bypass bot protection, or scrape Semrush.

TARGET AND SCOPE
- Primary URL: https://microsoft.ai/
- Also inspect: https://microsoft.ai/robots.txt, the declared XML sitemap, HTTP response headers, and the raw HTML <head>.
- Sample internal URLs from the sitemap for duplicate-title/meta, heading, thin-content and 404 checks. Record the sample and the sampling method.
- Do not generalise homepage-only results to the whole site. Label sitewide conclusions as unverified unless a site crawl was actually performed.

EVIDENCE RULES
- Separate OBSERVED (fetched value), DERIVED (calculated from observed values), INFERENCE (likely cause) and UNKNOWN (not measured).
- For every finding include: check id, request URL, HTTP status, relevant header or HTML selector/value, affected URL/element count, timestamp and collection method.
- Never treat a missing provider, unexecuted JavaScript check or unavailable Core Web Vitals measurement as a pass. Report it as UNKNOWN / NOT PERFORMED.
- Do not infer compression, image dimensions, duplicate titles or indexability from regex matches alone. Parse the document head separately from the body, and confirm the effective value with a real HTTP GET.
- Respect robots.txt, use a normal crawl delay, and do not test destructive or authenticated paths.
- Do not invent an impact score. If using SiteLens's weighted score model, state that the impact is derived from category weight and severity rules.

PILLAR 1 — CRAWLABILITY AND INDEXABILITY
1. Fetch robots.txt. Record status, User-agent groups, Allow/Disallow, Sitemap and crawl-delay directives.
2. Confirm the audited URL is allowed for a generic crawler.
3. Fetch the homepage with redirects followed. Record final URL, status, redirect chain and HTTPS/TLS validity.
4. Inspect the HTML <head> for rel=canonical. Confirm exactly one canonical and whether it is self-referencing.
5. Inspect meta robots, X-Robots-Tag and any conflicting indexability directive. Flag noindex/nofollow and contradictory combinations.
6. Fetch the declared sitemap. Record status, URL count and any sitemap index children.
7. State whether the raw HTML contains the primary content or depends on client-side rendering. Do not claim rendered completeness unless browser rendering was executed.
8. Check for broken internal links in the sampled scope and report the number of URLs actually probed.

PILLAR 2 — ON-PAGE AND INFORMATION ARCHITECTURE
1. Count <title> elements in the document <head> separately from SVG/body <title> elements. Report duplicate, missing and empty document titles.
2. Measure the document title length and flag values outside 30–60 characters.
3. Inspect meta name="description". Flag missing, empty, duplicate, short/long and keyword-stuffed descriptions.
4. Extract the heading outline. Report H1 count, H1→H3 continuity, skipped levels, empty headings and duplicate heading text.
5. Estimate visible word count from the raw HTML. Flag thin content below 300 words, and record whether the count is affected by navigation/footer boilerplate.
6. List broken internal references (404/410) with source URL, anchor text or resource selector, and target URL.
7. Check canonical/robots interactions, URL parameters, trailing-slash consistency and mixed content where the sample exposes them.

PILLAR 3 — AI BOT AND LLM CRAWLER ACCESS
1. In robots.txt, check the named groups for GPTBot, ClaudeBot, Claude-Web, Google-Extended, PerplexityBot, CCBot, Bytespider, Applebot-Extended, OAI-SearchBot and ChatGPT-User.
2. For each bot, report: explicitly listed / inherited from User-agent: * / blocked / allowed / unknown.
3. If a bot is not listed, do not claim it is "approved"; say it inherits the wildcard rule and state that rule.
4. Check for bot-specific meta robots, X-Robots-Tag or Cloudflare/WAF behaviour that could block LLM crawlers. Distinguish robots.txt permission from network-level blocking.

PILLAR 4 — PERFORMANCE AND CORE WEB VITALS
1. Record initial response time, page weight, HTML size, compression header, cache-control and server header from a real GET.
2. Count external scripts and identify scripts loaded without async/defer (or equivalent module deferral). List the render-blocking URLs.
3. Count stylesheets, images, fonts and third-party origins. Flag render-blocking CSS and unminified assets.
4. Check image alt coverage, explicit width/height, modern formats (AVIF/WebP), responsive srcset/sizes, lazy loading and file size where assets were actually downloaded.
5. Report Core Web Vitals ONLY when measured by PageSpeed Insights, CrUX, Lighthouse or equivalent. Record LCP, CLS, INP/TBT, FCP, TTFB and the measurement source. If unavailable, write UNKNOWN — DO NOT GUESS.
6. Separate lab/raw-fetch timings from field CWV. A 575 ms HTML fetch does not establish a good LCP.

OUTPUT FORMAT
1. Executive summary: overall health, highest-risk issue, confidence and scope.
2. Pillar scorecard: Crawlability, On-page, AI access, Performance. Use PASS / ACTION / UNKNOWN.
3. Findings table, ordered by severity and estimated health impact:
   | severity | check | category | evidence | affected count | root cause | recommended fix | verification |
4. AI crawler matrix with explicit/inherited/allowed/blocked/unknown.
5. Core Web Vitals table with value, source and measured/unknown status.
6. Evidence log: URL, status, header/selector, value, timestamp, collection method.
7. Prioritised remediation plan: fix, owner surface (HTML/header/robots/sitemap/CDN), effort, expected verification.
8. Limitations and unverified coverage. Include the exact internal URLs sampled.

STOP / FAIL-CLOSED RULES
- If the site returns a WAF challenge, bot block or non-HTML response, stop and report the failure. Do not fabricate a crawl.
- If the sitemap is unreachable, report that finding and limit sitewide claims.
- If a check needs JavaScript rendering or a third-party provider and it was not run, mark it UNKNOWN / NOT PERFORMED.
```

## Verified baseline from the SiteLens run

These are observations from the saved audit and a direct HTTP GET on 2026-11-02. They are not a substitute for a full Semrush crawl or field Core Web Vitals measurement.

### Crawlability and indexability

| Check | Observation | Status |
| --- | --- | --- |
| Homepage response | HTTP 200 at `https://microsoft.ai/` | Passed |
| HTTPS/TLS | HTTPS enabled; valid certificate; HTTP→HTTPS redirect passed | Passed |
| `robots.txt` | HTTP 200; `User-agent: *` / `Disallow:` / `Sitemap: https://microsoft.ai/sitemap_index.xml` | Passed |
| Wildcard access | Empty `Disallow` allows the homepage | Passed |
| Sitemap | `https://microsoft.ai/sitemap_index.xml` returned HTTP 200 | Passed |
| Canonical | One self-referencing canonical: `https://microsoft.ai/` | Passed |
| Meta robots | `index, follow, max-image-preview:large, max-snippet:-1, max-video-preview:-1` | Passed |
| `X-Robots-Tag` | Not returned; no conflict with meta robots | Passed |
| Raw HTML rendering | Primary content is present in static HTML; JavaScript execution not performed | Static only |
| Compression | SiteLens reported missing `Content-Encoding`; a direct GET with `Accept-Encoding` returned `br` | Conflict — verify with a GET that sends `Accept-Encoding` |

### On-page and information architecture

| Check | Observation | Status |
| --- | --- | --- |
| Document title | `Home \| Microsoft AI` (19 characters) | Warning: below 30–60 |
| Duplicate titles | SiteLens counted 4 `<title>` elements; direct head inspection found one document title plus three SVG accessibility titles for the privacy icon | SiteLens false positive — confirm in `<head>` only |
| Meta description | No `meta name="description"` in the head | Error |
| H1 | 1 H1: `Humanist Superintelligence` | Passed |
| H2 / H3 | 16 H2 and 31 H3; heading order check passed | Passed |
| Word count | Approximately 1,330 words | Passed (not thin) |
| Text-to-HTML ratio | 3% | Notice |
| Internal links | 65 internal links; 0 broken internal links in the checked sample | Passed |
| HTML size | 294,312 characters / ~287 KB | Notice (large document) |
| Image alt coverage | All 38 images have alt attributes | Passed |
| Image dimensions | SiteLens: 12 images missing width/height; independent regex: all 38 missing explicit attributes | Conflict — verify with a DOM-aware parser |
| Modern image formats | 12 images flagged by SiteLens; independent regex found 31 non-AVIF/WebP image references | Conflict — verify asset URLs |

### AI/LLM crawler access

`robots.txt` contains only a wildcard group with an empty `Disallow`, so no named AI crawler is explicitly blocked:

| Agent | Explicit rule | Effective access |
| --- | --- | --- |
| GPTBot | Not listed | Allowed by wildcard |
| ClaudeBot / Claude-Web | Not listed | Allowed by wildcard |
| Google-Extended | Not listed | Allowed by wildcard |
| PerplexityBot | Not listed | Allowed by wildcard |
| CCBot | Not listed | Allowed by wildcard |
| Bytespider | Not listed | Allowed by wildcard |
| Applebot-Extended | Not listed | Allowed by wildcard |
| OAI-SearchBot / ChatGPT-User | Not listed | Allowed by wildcard |

Caveat: robots.txt permission does not prove that Cloudflare/WAF rules will allow the bot.

### Performance and Core Web Vitals

| Signal | Observation | Status |
| --- | --- | --- |
| Initial HTML fetch | 575 ms across 1 request | Observed |
| Page weight | ~287 KB / 294,312 HTML characters | Observed |
| Server / cache | Cloudflare; `Cache-Control: max-age=600, must-revalidate` | Observed |
| External scripts | 10 external scripts | Observed |
| Render-blocking scripts | 8 scripts without async/defer (SiteLens) | Warning |
| Stylesheets | 2 external stylesheets; both flagged as potentially render-blocking | Notice |
| Images | 38 images; 36 lazy-loaded; 2 without `loading="lazy"` | Mixed |
| LCP / CLS / INP / TBT / FCP / TTFB | No PageSpeed Insights provider configured | Unknown — not measured |
| Core Web Vitals verdict | No field or lab data collected | Unknown — do not report as passed |

## Current remediation order

1. **Add a unique meta description** to the homepage. Verify one `meta name="description"` in `<head>` and that it is 70–160 characters.
2. **Lengthen the document title** to 30–60 characters while preserving the brand and page intent.
3. **Correct the audit parser's `<title>` count** so SVG/body titles do not produce a duplicate-title warning. Verify the document title count from `<head>` only.
4. **Verify compression with a normal GET** that sends `Accept-Encoding: gzip, br`. If Brotli is already served, close the SiteLens compression finding as a measurement error.
5. **Verify image width/height and format findings** with a DOM-aware parser and asset-by-asset checks before changing markup.
6. **Reduce render-blocking JavaScript/CSS** or defer non-critical scripts; re-measure with PageSpeed Insights/Lighthouse.
7. **Run a real field Core Web Vitals check** (PageSpeed Insights or CrUX) and record LCP, CLS, INP and TTFB before claiming performance is healthy.
