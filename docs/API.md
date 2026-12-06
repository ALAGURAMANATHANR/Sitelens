# API Contract - SiteLens

Base URL (development): `http://localhost:8081` (the Spring API; Apache occupies `8080` on this workstation).
All endpoints are prefixed with `/api`. All timestamps are ISO-8601 UTC (`2026-10-15T09:30:00Z`).

Guides: [`code-details.md`](./code-details.md) (architecture) · [`AUTH.md`](./AUTH.md) ·
[`DATABASE.md`](./DATABASE.md) · [`SECURITY.md`](./SECURITY.md) · [`HANDOFF.md`](./HANDOFF.md).

Authentication is available under `/api/auth`. Existing SEO endpoints remain public until
organization-scoped authorization is introduced. Public endpoints are protected by validation,
request-size limits and rate limiting.

### Authentication

- `POST /api/auth/register` creates an unverified account and emails a 4-digit verification code.
  Passwords must be 12–128 characters and contain uppercase and lowercase letters, a number,
  and a special character.
- `POST /api/auth/verify-email` accepts `{ "email": "...", "code": "0042" }`; codes expire
  after the configured `EMAIL_VERIFICATION_MINUTES` (10 minutes by default).
- `POST /api/auth/verify-email/resend` sends a replacement code when an unverified account
  exists and returns a generic response to avoid account enumeration.
- `GET /api/auth/google` redirects to Supabase Auth's Google provider. Configure the Google
  client ID/secret in Supabase Auth and allow the configured `SUPABASE_GOOGLE_REDIRECT_URL`.
- `POST /api/auth/login` returns a 15-minute bearer access token and sets a rotated refresh cookie.
- `POST /api/auth/refresh` rotates the HttpOnly refresh cookie and returns a new access token.
- `POST /api/auth/logout` revokes the refresh-token family and clears the cookie.
- `GET /api/auth/me` returns the authenticated user without password data.
- `POST /api/auth/password-reset/request` returns the same 202 response for known and unknown emails.
- `POST /api/auth/password-reset/confirm` consumes a single-use 60-minute reset token.

Set `APP_JWT_SECRET` to Base64-encoded random key material with at least 32 decoded bytes.
The `prod` profile refuses to start without a valid key. Outside `prod`, a random process-local
key is generated when the variable is missing, so access tokens do not survive a backend restart.
Refresh tokens are opaque, stored as
SHA-256 hashes, rotated on every refresh, and expire after seven days. Set `SMTP_HOST`,
`SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, and `SMTP_FROM` to deliver verification
codes and password reset links. Google OAuth credentials are held by Supabase Auth; the
backend only uses its publishable key to start the provider redirect.

## Response conventions

* **Success** → the resource DTO is returned directly (no envelope).
* **Error** → an error object is returned with a meaningful HTTP status:

```json
{
  "error": {
    "code": "PROVIDER_NOT_CONFIGURED",
    "message": "OpenAI is not configured.",
    "path": "/api/domain-rating",
    "timestamp": "2026-10-15T09:30:00Z",
    "details": {
      "provider": "openai",
      "missingProperties": ["OPENAI_API_KEY"],
      "howToFix": "Set OPENAI_API_KEY (and optionally OPENAI_MODEL) on the backend and restart the service. OpenAI domain values are estimates, not measured backlink data; keyword ranks never use OpenAI."
    }
  }
}
```

`details.provider` is the stable provider key (`openai`, `dataforseo`, or `serpapi`).
Provider choice is per operation. Organic ranks use measured providers only —
**SerpApi, then DataForSEO** — with bounded retries and per-provider circuit breaking.
OpenAI is never selected for a keyword rank. Domain metrics use OpenAI, then DataForSEO.
When no rank provider is configured, the rank endpoints return
`503 PROVIDER_NOT_CONFIGURED` naming `SERP_API_KEY` (the default selected provider) or the
DataForSEO variables when DataForSEO is the selected provider. When no domain provider is
configured, the domain endpoint names `OPENAI_API_KEY`.

### OpenSEO domain overview

- `POST /api/openseo/domain-overview` fetches and persists the current domain overview.
  The request accepts `domain` and optional `location` / `language` fields; omitted or blank
  market values default to United States (`2840`) and English (`en`). A location may be given
  as a supported DataForSEO code or name.
- `GET /api/openseo/domain-overview?domain=example.com` returns the latest snapshot for that
  domain and market. Optional `location` and `language` query parameters select another market.
- `organicTraffic` is DataForSEO Labs’ organic estimated traffic value (`etv`) rounded to the
  nearest integer. `organicKeywords` is its organic keyword count rounded to the nearest integer.
  These fields are measured-provider output, not a SiteLens scoring formula or OpenAI estimate.
  `organicProvider`, `organicSource`, and `organicStatus` describe their provenance and freshness;
  values remain `null` when the DataForSEO lookup is unavailable.
- Organic metrics are cached for 12 hours by domain and market. Existing authority and backlink
  fields retain their existing provider selection and provenance.

### Error codes

| Code | HTTP | Meaning |
|---|---|---|
| `INVALID_REQUEST` | 400 | Bean Validation failure or malformed body |
| `URL_NOT_ALLOWED` | 400 | URL failed validation / SSRF protection (private host, bad scheme, blocked port) |
| `UPSTREAM_FETCH_FAILED` | 502 | The audited website could not be fetched |
| `NOT_FOUND` | 404 | Resource does not exist |
| `VERIFICATION_CODE_INVALID` | 401 | Email verification code is incorrect or expired |
| `RATE_LIMITED` | 429 | Per-IP rate limit exceeded (`Retry-After` header set) |
| `PROVIDER_NOT_CONFIGURED` | 503 | Provider credentials missing — **never** returns fake metrics |
| `PROVIDER_TIMEOUT` | 504 | External provider timed out |
| `PROVIDER_QUOTA_EXCEEDED` | 429 | Provider reported quota/credit exhaustion |
| `PROVIDER_ERROR` | 502 | Provider returned an error or malformed payload |
| `INTERNAL` | 500 | Unexpected server error (no stack trace leaked) |

---

## `GET /api/providers`

Reports which external providers are configured. Used by the UI to render
"Provider not configured" states instead of fake data, and to label estimates.

```json
{
  "openai": {
    "configured": false,
    "displayName": "OpenAI",
    "estimates": true,
    "reason": "Set OPENAI_API_KEY (and optionally OPENAI_MODEL) on the backend to enable estimated domain authority metrics. Keyword rankings do not use OpenAI. Estimates are not measured SERP or backlink data."
  },
  "dataForSeo": {
    "configured": false,
    "displayName": "DataForSEO",
    "estimates": false,
    "reason": "Set DATAFORSEO_LOGIN and DATAFORSEO_PASSWORD on the backend to enable measured domain metrics and a measured rank failover."
  },
  "serpApi": {
    "configured": false,
    "displayName": "SerpApi",
    "estimates": false,
    "reason": "Set SERP_API_KEY on the backend to enable measured Google organic keyword-rank lookups. SerpApi does not provide backlink or domain-authority metrics."
  },
  "pageSpeed": {
    "configured": true,
    "displayName": "Google PageSpeed Insights",
    "estimates": false,
    "reason": null
  },
  "database": {
    "configured": true,
    "displayName": "Embedded H2 database",
    "estimates": false,
    "reason": "Running on the embedded H2 fallback. Set SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME and SPRING_DATASOURCE_PASSWORD to use Supabase/PostgreSQL."
  },
  "activeProvider": null,
  "activeDomainProvider": null,
  "providers": [
    { "key": "openai", "displayName": "OpenAI", "configured": false, "estimates": true, "reason": "..." },
    { "key": "dataforseo", "displayName": "DataForSEO", "configured": false, "estimates": false, "reason": "..." },
    { "key": "serpapi", "displayName": "SerpApi", "configured": false, "estimates": false, "reason": "..." },
    { "key": "pagespeed", "displayName": "Google PageSpeed Insights", "configured": true, "estimates": false, "reason": null },
    { "key": "database", "displayName": "Embedded H2 database", "configured": true, "estimates": false, "reason": "..." }
  ]
}
```

* `activeProvider` is the organic-rank provider: `serpapi`, `dataforseo`, or `null` when
  no measured rank provider is configured. **SerpApi when `SERP_API_KEY` is set, then
  DataForSEO**. OpenAI is never selected for ranks, and there is no estimate fallback.
* `activeDomainProvider` is the domain/backlink provider: `openai`, `dataforseo`, or
  `null`. **OpenAI takes precedence when `OPENAI_API_KEY` is set**, otherwise
  DataForSEO. SerpApi is never selected because it has no backlink index.
* `estimates: true` means the provider's domain figures are estimates. Only OpenAI is an
  estimating provider; it is not eligible for keyword ranks.
* `providers` is a flat list keyed by the stable provider IDs (`openai`,
  `dataforseo`, `serpapi`, `pagespeed`, `database`).
* The API keys and credentials are never included in this response.

---

## `GET /api/health`

Liveness/readiness probe for local process managers and containers. It performs a bounded
database connection check and does not call any external provider.

```json
{
  "status": "UP",
  "database": "UP",
  "timestamp": "2026-10-15T09:30:00Z"
}
```

Returns `200` when the database is reachable and `503` with `status`/`database` set to
`DOWN` otherwise. Provider credentials are reported by `GET /api/providers`, not here: a
missing paid-provider key is a valid deployment state for on-page audits.

---

## `GET /api/overview`

Dashboard aggregates. Every value is derived from persisted backend data.

```json
{
  "totalAudits": 12,
  "averageSeoScore": 74.5,
  "lastAuditAt": "2026-10-15T09:30:00Z",
  "scoreDistribution": [
    { "range": "0–49", "count": 1 },
    { "range": "50–69", "count": 3 },
    { "range": "70–89", "count": 6 },
    { "range": "90–100", "count": 2 }
  ],
  "recentAudits": [
    { "id": "b3f0...", "url": "https://example.com", "seoScore": 78, "criticalCount": 2, "warningCount": 5, "checkedAt": "2026-10-15T09:30:00Z" }
  ],
  "keywordSummary": { "tracked": 8, "improved": 3, "declined": 2, "unchanged": 2, "notFound": 1 },
  "rankTrend": [
    { "checkedAt": "2026-10-15T09:00:00Z", "keyword": "seo tools", "position": 7, "found": true }
  ],
  "domainSummary": {
    "configured": false,
    "provider": "OpenAI",
    "source": "openai-estimate",
    "domain": null,
    "metricName": "Estimated Domain Rank",
    "domainRank": null,
    "referringDomains": null,
    "backlinks": null,
    "lastUpdated": null
  },
  "recentActivity": [
    { "type": "audit", "message": "Audit completed for https://example.com — score 78", "at": "2026-10-15T09:30:00Z", "href": "/audits/b3f0..." }
  ]
}
```

Empty collections are returned as `[]`, never `null`.

`domainSummary.source` is `dataforseo` for measured snapshots and `openai-estimate` for
OpenAI estimates. SerpApi is not a domain provider, so it never appears here. When a
stored snapshot exists its own provider/source is reported even if the currently active
provider has changed, so the dashboard never relabels history.

---

## `POST /api/audits`

Request: `{ "url": "https://example.com/page" }`

Response `200`:

```json
{
  "id": "b3f0c1...",
  "url": "https://example.com/page",
  "finalUrl": "https://example.com/page",
  "httpStatus": 200,
  "redirects": [ { "from": "http://example.com/page", "to": "https://example.com/page", "status": 301 } ],
  "checkedAt": "2026-10-15T09:30:00Z",
  "seoScore": 78,
  "summary": {
    "critical": 2,
    "warning": 5,
    "passed": 18,
    "info": 1,
    "total": 29,
    "errors": 2,
    "warnings": 5,
    "notices": 1,
    "unavailable": 3
  },
  "categories": [
    { "key": "titles", "label": "Titles & Headings", "score": 82, "weight": 16, "maxScore": 100 }
  ],
  "findings": [
    {
      "id": "title-length",
      "category": "titles",
      "label": "Title tag length",
      "severity": "warning",
      "priority": "warning",
      "message": "Title is 82 characters; the recommended range is 30–60.",
      "recommendation": "Shorten the title to 60 characters or fewer.",
      "actual": "...",
      "expected": "30–60 characters",
      "source": "static-html",
      "requires": "none",
      "why": "Titles that are too long are truncated in search results, which can hide the value proposition.",
      "affected": [ "https://example.com/page" ]
    }
  ],
  "technical": {
    "pageSizeBytes": 48211,
    "htmlLength": 39102,
    "elapsedMs": 412,
    "images": { "total": 14, "withAlt": 11 },
    "links": {
      "internal": 22,
      "external": 6,
      "broken": 1,
      "brokenItems": [
        { "url": "https://example.com/missing", "status": 404, "reason": "HTTP 404" }
      ]
    }
  },
  "aiCrawlers": [
    {
      "key": "chatgpt-gptbot",
      "bot": "GPTBot",
      "engine": "ChatGPT / OpenAI",
      "surface": "OpenAI crawler used for model training and content discovery.",
      "status": "allowed",
      "explicit": true,
      "rule": "Allow: /",
      "note": "Explicitly allowed by the robots.txt group for GPTBot."
    }
  ],
  "analysisScope": {
    "staticHtml": true,
    "browserRendering": false,
    "pageSpeedInsights": false,
    "limitations": [
      "Analysis is based on the raw HTML fetched over HTTP. Client-side JavaScript was not executed, so checks of the rendered DOM (e.g. dynamically injected headings or attributes) are not included."
    ]
  }
}
```

* `severity` ∈ `critical | warning | passed | info | unavailable`.
  `summary.critical`, `warning`, `passed` and `info` are retained for
  backward compatibility; `errors`, `warnings` and `notices` are the public
  tiers used by the report UI.
* `summary.total` is the number of all findings, including `unavailable`
  checks. `summary.unavailable` is therefore a subset of `total`, not an
  additional issue count.
* `priority` ∈ `error | warning | notice | passed | unavailable`. Errors are
  critical-impact issues, warnings are medium-impact issues, and notices are
  low/informational and **never lower the core score**. `passed` and
  `unavailable` are not actionable issue tiers.
* `source` ∈ `static-html | http | pagespeed`.
* `requires` ∈ `none | rendering | external-service`. Findings marked
  `requires: rendering` must never be presented as if they were verified.
* `why` explains the impact and `affected` contains exact URLs, selectors or
  element snippets when the check captured them.
* The audit runs a catalog of **more than 140 checks** spanning crawlability,
  indexability, on-page SEO, technical/HTTPS, internal links, structured data,
  content quality, images, social metadata and performance/Core Web Vitals.
* Scores are severity-weighted per category: an error removes up to the full
  category weight, a warning removes up to one third, and notices, info and
  unavailable checks are excluded. The site-health score is the category-weight
  average of the category scores.
* When PageSpeed is not configured, the runtime performance category is returned
  with `severity: "unavailable"` findings explaining the missing configuration.
  No runtime metric is ever estimated or fabricated.
* `technical.links.brokenItems` is a bounded same-origin sample (up to three links);
  older stored reports may omit the field or return only `broken` count.
* `aiCrawlers` records the `robots.txt` decision for GPTBot, ClaudeBot,
  Google-Extended, PerplexityBot and Perplexity-User at the audited path. `status` is
  `allowed | blocked | unavailable`; `explicit` says whether a matching rule named the
  bot. This is crawl-permission evidence only, not a citation or ranking claim.
* Audit responses also include a nullable `rea` object. See
  [REA analytics](#rea-analytics) for its contract and availability rules.

### `GET /api/audits?page=0&size=20`

```json
{ "items": [ { "id": "...", "url": "...", "seoScore": 78, "criticalCount": 2, "warningCount": 5, "checkedAt": "..." } ],
  "page": 0, "size": 20, "total": 12 }
```

### `GET /api/audits/{id}`

Full report (same shape as the POST response) or `404 NOT_FOUND`.

### REA analytics

Audit responses (`POST /api/audits`, `GET /api/audits/{id}`) and domain-rating responses
(`POST /api/domain-rating`) may include a nullable `rea` object. The two parts are
independent: valuation can be available while the location grade is unavailable, or the
reverse. Older stored audits may omit `rea` entirely.

```json
{
  "rea": {
    "generatedAt": "2026-11-04T09:30:00Z",
    "domain": "example.com",
    "valuation": {
      "domain": "example.com",
      "currency": "USD",
      "low": 43500,
      "mid": 63900,
      "high": 84400,
      "confidence": "high",
      "confidenceScore": 85,
      "drivers": [
        { "key": "domainRank", "label": "Domain Rank", "value": "42/100", "detail": "Authority base; 0-100 provider metric, not Moz Domain Authority." },
        { "key": "referringDomains", "label": "Referring domains", "value": "1,204", "detail": "Independent linking-domain breadth used as a logarithmic multiplier." },
        { "key": "backlinks", "label": "Backlinks", "value": "34,021", "detail": "Total link volume used as a smaller logarithmic multiplier." },
        { "key": "provenance", "label": "Input provenance", "value": "dataforseo", "detail": "Measured from dataforseo." }
      ],
      "methodology": "Indicative USD range = authority base (1200 + 65000 x Domain Rank^1.8) x (1 + 0.55 x log10(1 + referring domains) + 0.35 x log10(1 + backlinks)), rounded to a coarse currency step. Missing metrics contribute nothing rather than an estimate.",
      "asOf": "2026-11-04T09:00:00Z",
      "limitations": [
        "REA valuation is a deterministic model estimate from point-in-time domain authority inputs. It is not an appraisal, broker opinion, listing price or liquidity guarantee.",
        "The valuation range expresses input coverage and model uncertainty, not a statistically calibrated confidence interval.",
        "The location grade describes on-page local/real-estate evidence. It is not a market grade, property valuation or verification of a business listing."
      ]
    },
    "valuationStatus": "available",
    "valuationReason": null,
    "location": {
      "score": 85,
      "grade": "B",
      "label": "Good local evidence",
      "indices": [
        { "key": "entity", "label": "Local entity markup", "score": 100, "weight": 30, "evidence": "Real-estate entity type detected in structured data." },
        { "key": "address", "label": "Address coverage", "score": 100, "weight": 20, "evidence": "Postal address markup detected. Geographic coordinates detected." },
        { "key": "serviceArea", "label": "Service area", "score": 60, "weight": 20, "evidence": "areaServed or serves field detected." },
        { "key": "contact", "label": "Contact surfaces", "score": 50, "weight": 15, "evidence": "Telephone link or telephone field detected." },
        { "key": "trust", "label": "Listing trust", "score": 100, "weight": 15, "evidence": "Review or aggregateRating markup detected. sameAs profile links detected." }
      ],
      "signals": [
        "Real-estate entity markup",
        "Postal address",
        "Geo coordinates",
        "areaServed",
        "Telephone",
        "Reviews",
        "sameAs profiles"
      ],
      "limitations": [
        "Location grade is derived from on-page entity markup, address, service-area, contact and trust evidence in the fetched HTML.",
        "It is not a market grade, property valuation or verified business listing.",
        "Client-rendered content and third-party listing platforms were not executed or checked.",
        "A high grade does not guarantee local rankings or lead volume."
      ]
    },
    "locationStatus": "available",
    "locationReason": null,
    "limitations": [
      "REA valuation is a deterministic model estimate from point-in-time domain authority inputs. It is not an appraisal, broker opinion, listing price or liquidity guarantee.",
      "The location grade describes on-page local/real-estate evidence. It is not a market grade, property valuation or verification of a business listing."
    ]
  }
}
```

* `valuationStatus` and `locationStatus` are `available | unavailable`. When unavailable,
  the matching `valuation` or `location` value is `null`, and `valuationReason` or
  `locationReason` explains what is missing. No fallback value is invented.
* `valuation` requires a stored domain-authority snapshot with at least one usable input.
  `low`/`mid`/`high` are whole USD values. `confidence` is `low | medium | high` and
  reflects input coverage and provider provenance, not a calibrated statistical interval.
  `drivers` exposes each input and how it affected the model.
* `location` is built from the fetched page's static HTML. `indices` are weighted
  components (entity, address, service area, contact, trust); `score` is their weighted
  total and `grade` is the corresponding letter. This is local-search evidence only.
* `limitations` is a combined list for the report; per-part limitations are also retained
  on `valuation` and `location`.
* Audit valuation uses the latest stored domain-authority snapshot for the audited domain.
  Run `POST /api/domain-rating` first when a snapshot is not available.

---

## `POST /api/ai-visibility`

Request: `{ "url": "https://example.com/pricing" }`

Fetches the page and its `robots.txt`, then returns evidence SiteLens can verify locally:
brand extraction, neutral prompt templates, readiness signals, and AI crawler permission.
It does **not** call ChatGPT, Claude, Perplexity or Google AI Overviews, and it does not
claim that any engine cited the page.

```json
{
  "requestedUrl": "https://example.com/pricing",
  "finalUrl": "https://example.com/pricing",
  "checkedAt": "2026-11-04T09:30:00Z",
  "brand": {
    "name": "Acme Labs",
    "domain": "example.com",
    "source": "og:site_name",
    "mentions": { "title": 1, "description": 1, "h1": 1, "headings": 2, "body": 4 },
    "signals": ["og:site_name", "page title mention", "H1 mention"]
  },
  "readinessScore": 80,
  "readinessSignals": [
    { "label": "AI crawlers allowed", "present": false, "detail": "4 allowed, 1 blocked, 0 unknown of 5 AI crawlers" },
    { "label": "Brand in title", "present": true, "detail": "The page title mentions the brand." }
  ],
  "crawlers": [
    {
      "key": "chatgpt-gptbot",
      "bot": "GPTBot",
      "engine": "ChatGPT / OpenAI",
      "surface": "OpenAI crawler used for model training and content discovery.",
      "status": "allowed",
      "explicit": true,
      "rule": "Allow: /",
      "note": "Explicitly allowed by the robots.txt group for GPTBot."
    }
  ],
  "prompts": [
    {
      "id": "brand-definition",
      "prompt": "What is Acme Labs?",
      "intent": "Brand definition",
      "sourceSignals": ["Brand appears in the page title.", "Primary heading mentions the brand."],
      "citations": []
    }
  ],
  "measurement": {
    "status": "unavailable",
    "summary": "No ChatGPT, Claude, Perplexity or Google AI Overviews answer/citation provider is configured.",
    "engines": [
      { "key": "chatgpt", "label": "ChatGPT", "status": "not-configured", "reason": "No ChatGPT answer or citation provider is configured." },
      { "key": "claude", "label": "Claude", "status": "not-configured", "reason": "No Claude answer or citation provider is configured." },
      { "key": "perplexity", "label": "Perplexity", "status": "not-configured", "reason": "No Perplexity answer or citation provider is configured." },
      { "key": "google-ai-overviews", "label": "Google AI Overviews", "status": "not-configured", "reason": "No Google AI Overviews answer or citation provider is configured." }
    ]
  },
  "limitations": [
    "Live generative-search citations are not measured because no AI-search data provider is configured. The prompt board shows prompts and on-page brand evidence only."
  ]
}
```

* `brand.source` is the strongest local signal found, in this order: `og:site_name`,
  `application-name`, JSON-LD `Organization`/`WebSite`/`LocalBusiness`/`Person` name,
  a brand-looking segment of the page title, then the domain label.
* `mentions` counts case-insensitive, word-boundary occurrences in the title, meta
  description, first H1, all headings and body text.
* `readinessScore` is local evidence, **not a visibility rank**: 60 points scaled by the
  proportion of AI crawlers allowed, plus 8 points for each of five present brand signals,
  capped at 100. `readinessSignals` shows each component.
* `crawlers` covers GPTBot, ClaudeBot, Google-Extended, PerplexityBot and Perplexity-User.
  `status` ∈ `allowed | blocked | unavailable`; `explicit` is true when a robots.txt group
  named that bot. A missing `robots.txt` (HTTP 404) is treated as allowed by default. A
  fetch error or non-2xx/non-404 response is `unavailable`, never silently treated as
  blocked or allowed.
* `Google-Extended` controls Gemini/Vertex AI training and grounding. It does not by
  itself control Google AI Overviews, which also depends on Googlebot.
* `prompts` are neutral templates derived from the brand name and observed evidence, not
  measured search demand. `citations` is empty while no generative-search provider exists.
* `measurement.status` is `unavailable` and each engine is `not-configured` in the current
  deployment. A future provider may return measured citations; no values are fabricated.
* The URL is fetched through the same SSRF guard and HTML limits as an audit.

---

## `POST /api/competitors/benchmark`

Request:

```json
{
  "primaryUrl": "https://example.com",
  "competitorUrls": ["https://competitor-one.com", "https://competitor-two.com"]
}
```

* One primary URL and one to three competitor URLs are required. Each URL must be unique
  after trimming, lowercasing and removing trailing slashes.
* Every site gets a **fresh full audit** in parallel, so the comparison reuses the normal
  scoring, broken-link sample, AI crawler evidence and optional PageSpeed metrics.
* A failure for one site does not hide the others. The failed result has `measured: false`,
  `error.code` and `error.message`; successful results remain complete.

```json
{
  "checkedAt": "2026-11-04T09:30:00Z",
  "results": [
    {
      "role": "primary",
      "requestedUrl": "https://example.com",
      "finalUrl": "https://example.com/",
      "domain": "example.com",
      "auditId": "b3f0c1...",
      "checkedAt": "2026-11-04T09:30:00Z",
      "measured": true,
      "seoScore": 78,
      "issues": { "errors": 2, "warnings": 5, "notices": 1, "unavailable": 3 },
      "coreWebVitals": { "lcp": "2.1 s", "cls": "0.05", "inp": "180 ms", "status": "passed", "measured": true },
      "aiCrawlers": [
        {
          "key": "chatgpt-gptbot", "bot": "GPTBot", "engine": "ChatGPT / OpenAI",
          "surface": "OpenAI crawler used for model training and content discovery.",
          "status": "allowed", "explicit": true, "rule": "Allow: /",
          "note": "Explicitly allowed by the robots.txt group for GPTBot."
        }
      ],
      "aiCrawlerSummary": { "allowed": 4, "blocked": 1, "unknown": 0, "total": 5 },
      "error": null
    },
    {
      "role": "competitor",
      "requestedUrl": "https://blocked.example",
      "finalUrl": null,
      "domain": "blocked.example",
      "auditId": null,
      "checkedAt": null,
      "measured": false,
      "seoScore": null,
      "issues": null,
      "coreWebVitals": { "lcp": null, "cls": null, "inp": null, "status": "unavailable", "measured": false },
      "aiCrawlers": [],
      "aiCrawlerSummary": { "allowed": 0, "blocked": 0, "unknown": 0, "total": 0 },
      "error": { "code": "URL_NOT_ALLOWED", "message": "The host resolves to a private address." }
    }
  ],
  "limitations": [
    "Every site is audited independently from its current public HTML. Client-side JavaScript is not executed, so dynamically injected content is not compared."
  ]
}
```

* `role` ∈ `primary | competitor`. `auditId` is the stored full report for a successful
  site; use `GET /api/audits/{id}` for complete findings.
* `issues` counts public priorities; `passed` findings are intentionally omitted from the
  comparison counts.
* `coreWebVitals.measured` is false and the values are `null` when PageSpeed is not
  configured. `status` is the CWV finding priority or `unavailable`.
* The request is bounded to four fresh audits, so it has a lower rate limit than the
  read-only endpoints.

---

## `POST /api/security/scan`

Request: `{ "url": "https://example.com/page" }`

Fetches the page through the SSRF-safe page fetcher and evaluates security headers,
cookie flags, common CSP weaknesses, mixed content, forms and other static HTML signals.
The rule engine is deterministic and Semgrep-inspired; it does **not** invoke the Semgrep
CLI, inspect a source repository or dependencies, execute JavaScript, test authenticated
areas or send attack payloads. Findings describe observable hardening gaps, not proof of
exploitability.

```json
{
  "requestedUrl": "https://example.com/page",
  "finalUrl": "https://example.com/page",
  "checkedAt": "2026-11-04T09:30:00Z",
  "score": 62,
  "grade": "D",
  "summary": { "critical": 0, "high": 2, "medium": 1, "low": 2, "passed": 4, "total": 17 },
  "engine": {
    "name": "SiteLens Semgrep Ruleset",
    "mode": "static-html+headers",
    "rulesEvaluated": 21,
    "description": "Semgrep-inspired deterministic rules over fetched HTML and response headers. No Semgrep process, source repository or attack payload is used."
  },
  "headers": [
    {
      "key": "content-security-policy",
      "label": "Content-Security-Policy",
      "status": "missing",
      "value": null,
      "expected": "A restrictive policy that limits script, style, frame and network origins.",
      "severity": "high",
      "owasp": "A05:2021 Security Misconfiguration",
      "why": "CSP reduces the impact of cross-site scripting and unexpected third-party resources.",
      "recommendation": "Send a Content-Security-Policy header with explicit default-src, script-src, object-src and frame-ancestors directives.",
      "snippet": "Content-Security-Policy: default-src 'self'; script-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'"
    }
  ],
  "findings": [
    {
      "ruleId": "SEC-HEADER-CONTENT_SECURITY_POLICY",
      "title": "Content-Security-Policy",
      "severity": "high",
      "owasp": "A05:2021 Security Misconfiguration",
      "category": "headers",
      "evidence": "Response header not present.",
      "recommendation": "Send a Content-Security-Policy header with explicit default-src, script-src, object-src and frame-ancestors directives.",
      "snippet": "Content-Security-Policy: default-src 'self'; script-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'"
    }
  ],
  "limitations": [
    "The scan evaluates response headers and raw HTML only. JavaScript execution, authenticated areas, source code, dependency manifests, server configuration and runtime behaviour were not tested.",
    "A missing or weak header is a hardening opportunity. It does not prove that an application is exploitable, and no attack payloads were sent.",
    "Content-Security-Policy evaluation checks common weak directives and frame-ancestors coverage; full browser policy semantics and every directive are not simulated."
  ]
}
```

* `score` starts at 100 and applies bounded deductions for missing or weak controls.
  `grade` maps the score to `A`–`F`; it is a posture summary, not a CVSS score.
* `headers` has one row per evaluated response-header rule. `status` is
  `present | missing | weak | not-applicable`. `severity` is the impact if the control is
  absent or weak; a present control keeps its rule severity for context.
* `findings` contains actionable static findings with `ruleId`, OWASP category, observed
  evidence and a remediation `snippet`. Findings are not duplicated per header check.
* `engine.rulesEvaluated` counts the header rules plus HTML rules that ran; it is not a
  promise that every possible vulnerability class was covered.
* The URL uses the same validation, SSRF protection, fetch limits and redirect handling as
  an audit. The endpoint is rate-limited to `10/min` per client IP.

---

## MCP-style agent endpoints

These endpoints are **read-only JSON over HTTP**, not a protocol-level MCP server. They
project audits already stored by SiteLens. Run `POST /api/audits` (or a competitor
benchmark) before querying a URL for the first time. A bridge can register the three tools
using the manifest.

### `GET /api/mcp/manifest`

Returns the tool names, descriptions, HTTP methods, endpoints, parameters, return types
and limitations. Tools:

| Tool | Endpoint | Purpose |
|---|---|---|
| `sitelens_site_health` | `/api/mcp/site-health` | Compact score, issue counts, category scores, AI crawler summary and top issues |
| `sitelens_broken_links` | `/api/mcp/broken-links` | Broken-link count plus detailed items when the stored report has them |
| `sitelens_audit_report` | `/api/mcp/audit-report` | Complete stored audit report |

Each endpoint accepts either `auditId` or `url` as a query parameter. `auditId` takes
precedence; `url` resolves the latest stored audit whose requested or final URL matches.
With neither parameter the API returns `400 INVALID_REQUEST`; an unknown value returns
`404 NOT_FOUND` with a message to run an audit first.

```json
{
  "tool": "sitelens_audit_report",
  "auditId": "b3f0c1...",
  "report": { "id": "b3f0c1...", "url": "https://example.com", "seoScore": 78 }
}
```

The manifest's transport field is `JSON over HTTP; call the endpoints directly or register
them as MCP tools in a bridge.` No new network request is started by these endpoints.

---

## `POST /api/domain-rating`

Request: `{ "domain": "example.com" }`

The active domain provider supplies the metrics. If both domain providers are configured,
the OpenAI-compatible LLM takes precedence; if only DataForSEO is configured, it returns
measured data. The LLM endpoint may be OpenAI or an OpenAI-compatible gateway such as
OpenRouter, selected with `OPENAI_BASE_URL`; its provenance label remains
`openai-estimate`. SerpApi is a rank-only provider and is never used here. The `source`
field always states which kind of value the response contains.

**Measured (DataForSEO):**

```json
{
  "domain": "example.com",
  "provider": "DataForSEO",
  "providerKey": "dataforseo",
  "source": "dataforseo",
  "metricName": "Domain Rank",
  "metrics": { "domainRank": 42, "referringDomains": 1204, "backlinks": 34021, "referringPages": null },
  "history": [
    { "recordedAt": "2026-10-14T09:00:00Z", "domainRank": 41, "referringDomains": 1198, "backlinks": 33900, "source": "dataforseo" }
  ],
  "fetchedAt": "2026-10-15T09:30:00Z",
  "freshness": "live",
  "notes": [
    "Domain Rank is DataForSEO's proprietary metric and is not Moz Domain Authority."
  ]
}
```

**Estimated (OpenAI):**

```json
{
  "domain": "example.com",
  "provider": "OpenAI",
  "providerKey": "openai",
  "source": "openai-estimate",
  "metricName": "Estimated Domain Rank",
  "metrics": { "domainRank": 61, "referringDomains": null, "backlinks": null, "referringPages": null },
  "history": [
    { "recordedAt": "2026-10-15T09:30:00Z", "domainRank": 61, "referringDomains": null, "backlinks": null, "source": "openai-estimate" }
  ],
  "fetchedAt": "2026-10-15T09:30:00Z",
  "freshness": "live",
  "notes": [
    "Estimated by OpenAI from general knowledge; this is not a measured backlink index.",
    "OpenAI cannot measure referring-domain or backlink counts, so those values are null.",
    "The estimated Domain Rank (0-100) is not Moz Domain Authority."
  ]
}
```

* `source` ∈ `dataforseo | openai-estimate`. SerpApi is never reported here.
* `freshness` ∈ `live | cached`.
* OpenAI has no live backlink index: `referringDomains`, `backlinks` and `referringPages`
  are always `null` on estimated responses, never invented. Its `domainRank` is a
  0–100 estimate, not a measured backlink score.
* Snapshots and history are partitioned by provider. Estimated and measured values are
  never mixed in one series. A reference to the same domain is de-duplicated only within
  the same provider and the 24-hour dedupe window.
* Missing credentials → `503 PROVIDER_NOT_CONFIGURED` with `details.provider` naming the
  provider to configure. Values are `null`, never invented.
* Each metric is labelled with its provider; `metricName` is never relabelled as "Moz
  Domain Authority".
* Domain-rating responses also include the nullable `rea` object described in
  [REA analytics](#rea-analytics). It is derived from the stored metrics and keeps
  measured versus estimated provenance explicit.

---

## `POST /api/keyword-rank`

Request:

```json
{ "keyword": "seo tools", "domain": "example.com", "location": "2840", "language": "en", "device": "Desktop" }
```

`location` accepts a supported location code (`2840`), a supported location name
(`United States`), or a convenience ISO 3166-1 alpha-2 alias (`us`, `gb`, `uk`, `ca`,
`au`, `in`, `de`, `fr`, `es`, `it`, `br`, `nl`, `jp`). Aliases resolve to the canonical
location code before lookup, so history identity never changes between `us` and `2840`;
`language` accepts a code (`en`) or name (`English`); `device` is `Desktop` or `Mobile`.

Response `200`:

```json
{
  "keywordKey": "k_5f3a9c1d2e4b6a8f",
  "keyword": "seo tools",
  "targetDomain": "example.com",
  "location": { "code": "2840", "name": "United States" },
  "language": { "code": "en", "name": "English" },
  "device": "Desktop",
  "checkedAt": "2026-10-15T09:30:00Z",
  "found": true,
  "position": 7,
  "positionLabel": "7",
  "previousPosition": 9,
  "change": 2,
  "depthChecked": 100,
  "result": {
    "url": "https://example.com/blog/seo-tools",
    "title": "The best SEO tools — Example",
    "snippet": "Compare the top SEO tools for audits, rank tracking ..."
  },
  "serpFeatures": [
    { "key": "featured_snippet", "label": "Featured snippet" },
    { "key": "people_also_ask", "label": "People also ask" },
    { "key": "video", "label": "Video" }
  ],
  "provider": "DataForSEO",
  "source": "dataforseo",
  "fallbackUsed": false,
  "freshness": "live",
  "history": [ { "checkedAt": "2026-10-14T09:00:00Z", "position": 9, "found": true, "source": "dataforseo" } ]
}
```

The organic-rank provider chain is **SerpApi → DataForSEO**, both measured. Once a
provider returns a result, the observation stores that provider — never the primary
provider that failed. Each measured provider gets up to `SERP_PROVIDER_MAX_ATTEMPTS`
attempts with backoff, and repeated failures open a per-process circuit for
`SERP_PROVIDER_CIRCUIT_COOLDOWN_MS`. When every measured provider is unavailable,
the request returns `502`/`504`/`429` with `details.attempts` describing each provider
attempt. No estimate is substituted for a measured rank.

When SerpApi answers, the same shape is returned with `provider: "SerpApi"` and
`source: "serpapi"`; its positions, URLs, titles and snippets come from measured Google
organic results. When DataForSEO answers after a SerpApi failure, `fallbackUsed` is
`true` and the stored provider is `dataforseo`.

**Not found:**

```json
{ "found": false, "position": null, "positionLabel": "Not found in the first 100 results checked.",
  "previousPosition": 42, "change": null, "result": null }
```

* `position` is `null` when not found — **position 0 is never used**.
* `change` = `previousPosition - position` (positive ⇒ improved). `null` when either side is missing.
* `previousPosition`/`change` are only computed against the previous observation from the
  **same provider**. Switching between SerpApi and DataForSEO resets the comparison instead
  of producing a misleading delta.
* `source` ∈ `dataforseo | serpapi` for new observations. Every history entry carries the
  label of the provider that produced it. Historical rows recorded before OpenAI was
  removed from the rank path may still contain `openai-estimate`; they are returned for
  provenance and are never used as the baseline for a measured check.
* `serpFeatures` lists stable keys observed on the results page (`featured_snippet`,
  `knowledge_panel`, `local_pack`, `people_also_ask`, `image_pack`, `video`,
  `top_stories`, `shopping`, `sitelinks`, `ai_overview`, `answer_box`,
  `rich_snippet`, `news`, `discussions`, `related_searches`). Labels are supplied by the
  backend; unknown stored keys are preserved and humanized.
* `fallbackUsed` is `true` when the result came from a provider later in the chain, not
  the first configured measured provider.
* `keywordKey` = `"k_" + first 16 hex chars of SHA-256` over
  `normalizedKeyword|normalizedDomain|locationCode|languageCode|device`
  (lowercase, trimmed keyword and domain). This key is the stable history identifier.
* `freshness` ∈ `live | cached`. `cached` means the result came from the keyword
  dedupe window or from a provider's short TTL cache; it is still a real observation,
  not an estimate. A repeated check is served from the dedupe window only when the
  previous observation came from the same provider.
* Missing credentials → `503 PROVIDER_NOT_CONFIGURED` with `details.missingProperties`
  naming `SERP_API_KEY` or the DataForSEO variables. OpenAI credentials never satisfy a
  keyword-rank request. SerpApi HTTP 401/403 is also mapped to this code; HTTP 429 maps
  to `PROVIDER_QUOTA_EXCEEDED`.

### `GET /api/keywords`

Stored keyword identities with their latest ranking. The standalone tracker UI has been
removed, but this endpoint remains for the rank checker and reports:

```json
{ "items": [ {
    "keywordKey": "k_5f3a...", "keyword": "seo tools", "targetDomain": "example.com",
    "location": { "code": "2840", "name": "United States" },
    "language": { "code": "en", "name": "English" },
    "device": "Desktop", "lastCheckedAt": "2026-10-15T09:30:00Z",
    "lastPosition": 7, "previousPosition": 9, "change": 2, "found": true,
    "provider": "DataForSEO", "source": "dataforseo", "depthChecked": 100,
    "serpFeatures": [ { "key": "people_also_ask", "label": "People also ask" } ]
} ] }
```

`source` describes the latest observation and distinguishes SerpApi (`serpapi`) from
DataForSEO (`dataforseo`) measurements. Legacy `openai-estimate` rows may still appear
for provenance but are never produced by a new check. `provider` is the display name of
that same observation; `serpFeatures` belongs to that latest check. `lastCheckedAt`,
`provider` and `source` are `null` when the identity exists but has no stored observation.

### `GET /api/keywords/{keywordKey}/history`

Optional ISO-8601 query parameters `from` and `to` filter the inclusive date range:
`?from=2026-10-01T00:00:00Z&to=2026-10-15T23:59:59Z`. `from` must not be after `to`.

```json
{
  "keywordKey": "k_5f3a...",
  "keyword": "seo tools",
  "targetDomain": "example.com",
  "location": { "code": "2840", "name": "United States" },
  "language": { "code": "en", "name": "English" },
  "device": "Desktop",
  "entries": [
    { "checkedAt": "2026-10-13T09:00:00Z", "position": 12, "found": true,
      "provider": "DataForSEO", "source": "dataforseo", "depthChecked": 100,
      "serpFeatures": [] },
    { "checkedAt": "2026-10-14T09:00:00Z", "position": 9, "found": true,
      "provider": "DataForSEO", "source": "dataforseo", "depthChecked": 100,
      "serpFeatures": [ { "key": "video", "label": "Video" } ] },
    { "checkedAt": "2026-10-15T09:00:00Z", "position": null, "found": false,
      "provider": "DataForSEO", "source": "dataforseo", "depthChecked": 100,
      "serpFeatures": [ { "key": "ai_overview", "label": "AI overview" } ] }
  ]
}
```

Entries are ordered oldest → newest. Not-found entries carry `position: null` so charts can
show a gap instead of a misleading zero. Each entry's `provider` is the display name of
the provider that answered; `source` is the stable key (`serpapi` or `dataforseo`).
Historical pre-removal rows may still carry `openai-estimate`. `serpFeatures` is stored
per observation.

### `POST /api/keywords/check-now`

Queue-shaped on-demand check for clients that cannot hold a synchronous connection. The
request body is identical to `POST /api/keyword-rank`. Validation happens before
enqueueing, so malformed locations/devices still return `400 INVALID_REQUEST`.

Response `202 Accepted` with a `Location` header of
`/api/keywords/check-now/{jobId}`:

```json
{
  "jobId": "0d7f3b1e-8f6a-4f2e-b1f0-5f7e4c2a9d10",
  "status": "QUEUED",
  "keywordKey": "k_5f3a...",
  "createdAt": "2026-10-15T09:30:00Z",
  "startedAt": null,
  "completedAt": null,
  "result": null,
  "error": null
}
```

### `GET /api/keywords/check-now/{jobId}`

Poll the job. `status` ∈ `QUEUED | RUNNING | SUCCEEDED | FAILED`. On success
`result` is the normal `POST /api/keyword-rank` response. On failure `error` carries the
same `code`, `message` and `details` shape as the error envelope; the job's HTTP response
is still `200` so the client can render the terminal state. Jobs are retained in memory
with a bounded completed-job history; production deployments should persist this queue.

The backend also has an opt-in local scheduler (`KEYWORD_SCHEDULER_ENABLED=false` by
default). It checks the oldest due trackers, at most `KEYWORD_SCHEDULER_BATCH_SIZE` per
tick, through the same rank service and provider chain. Scheduled checks do not create
pollable jobs. See [RANK_TRACKER.md](RANK_TRACKER.md) for scheduling and scaling rules.

### `GET /api/serp/overview`

Current rank snapshot, deltas and SERP feature breakdown for the dashboard. Optional
`keywordKey` and `domain` filters narrow the view and can be combined (a keyword key that
does not belong to the domain returns an empty result). Without either filter, all stored
keyword identities are returned. This endpoint reads persisted observations only and
never calls a provider.

```json
{
  "generatedAt": "2026-10-15T09:31:00Z",
  "trackedKeywords": 8,
  "found": 6,
  "notFound": 1,
  "unchecked": 1,
  "improved": 3,
  "declined": 2,
  "unchanged": 2,
  "averagePosition": 12.4,
  "featureBreakdown": [
    { "key": "people_also_ask", "label": "People also ask", "count": 4 },
    { "key": "video", "label": "Video", "count": 2 }
  ],
  "items": [
    {
      "keywordKey": "k_5f3a...", "keyword": "seo tools", "targetDomain": "example.com",
      "location": { "code": "2840", "name": "United States" },
      "language": { "code": "en", "name": "English" }, "device": "Desktop",
      "checkedAt": "2026-10-15T09:30:00Z", "found": true, "position": 7,
      "previousPosition": 9, "change": 2, "provider": "DataForSEO",
      "source": "dataforseo",
      "serpFeatures": [ { "key": "people_also_ask", "label": "People also ask" } ]
    }
  ]
}
```

`improved`/`declined`/`unchanged` count non-null deltas only. `averagePosition` is
`null` when no stored keyword currently has a position. `unchecked` counts identities
with no stored observation (for example a check that failed after the identity was
created); those are never counted as `notFound` and their item has `checkedAt`,
`provider`, `source` and `position` set to `null`. `featureBreakdown` counts the latest
observation per keyword, not historical occurrences.

---

## Rate limits & payloads

* Request bodies are limited to **64 KB**; larger payloads → `413`.
* Per-client-IP limits: audits `10/min`, competitor benchmarks `5/min`, AI visibility
  `20/min`, domain rating `10/min`, security scans `10/min`, keyword rank and
  `POST /api/keywords/check-now` `20/min`, MCP `120/min`, everything else `120/min`.
  Exceeding → `429 RATE_LIMITED` with `Retry-After`. Provider calls also use a
  per-provider in-process token bucket (`SERP_PROVIDER_REQUESTS_PER_MINUTE`).
