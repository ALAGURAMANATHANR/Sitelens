# SiteLens

**Analyze • Optimize • Rank** — a production-oriented SEO, security and real-estate
analytics workspace: site audits, domain/backlink metrics, measured keyword rank
checking, AI-search readiness, competitor benchmarking, static security posture,
REA valuation/location evidence, and reporting, with a React + TypeScript dashboard
and a Spring Boot API.

- **Frontend:** React 18.3, React Router 6.28, strict TypeScript 5.6, Vite 5.4,
  Tailwind CSS 3.4, Recharts 2.15, lucide-react, Vitest 2.1 + Testing Library
- **Backend:** Java 21, Spring Boot 3.5 (Web, Validation, Data JPA), Maven,
  Jsoup 1.18, Jackson, Jakarta Bean Validation, Flyway
- **Database:** Supabase/PostgreSQL 16 (Flyway migrations) — embedded H2 file/memory
  fallback for local development and tests
- **Providers:** SerpApi (measured Google organic ranks), DataForSEO (measured domain
  metrics + measured rank failover), OpenAI-compatible LLM (OpenAI or OpenRouter;
  estimated domain metrics only, never keyword ranks), Google PageSpeed Insights
  (optional)
- **AI and agent surfaces:** on-page AI-readiness evidence, robots.txt permissions for
  GPTBot/ClaudeBot/Google-Extended/PerplexityBot/Perplexity-User, read-only MCP-style
  JSON projections, and a deterministic coding-agent fix brief
- **Audit engine:** 140+ on-page checks across crawlability, indexability, technical/HTTPS,
  links, structured data, content and Core Web Vitals, with Errors/Warnings/Notices
  prioritization and severity-weighted Site Health scoring
- **Security surface:** deterministic Semgrep-inspired rules over response headers and
  static HTML, mapped to OWASP risks with prioritized, copyable remediation snippets
- **REA analytics:** transparent USD domain-valuation ranges from authority inputs and an
  on-page local/real-estate location grade; unavailable evidence is labelled instead of
  being filled with invented values

---

## Architecture documentation

- **Master guide (flows, data, env, providers):** [`docs/code-details.md`](docs/code-details.md)
- **Docs index:** [`docs/README.md`](docs/README.md)
- **Module READMEs:** next to code under `backend/`, `database/`, and `frontend/src/`
- **HTTP contract:** [`docs/API.md`](docs/API.md)

## Repository layout

```
seo/
├── docs/code-details.md               # Master architecture & data flows
├── docs/API.md                       # Authoritative API contract
├── docs/RANK_TRACKER.md              # Rank-checker architecture and operations
├── database/migrations/              # SQL schema (PostgreSQL / Supabase)
├── backend/                          # Spring Boot service
│   └── src/main/resources/db/migration/V1__initial_schema.sql
├── frontend/                         # React + Vite dashboard
├── docker-compose.yml                # PostgreSQL + backend + nginx dashboard
└── .github/workflows/ci.yml          # Backend tests and frontend checks
```

Backend packages: `controller` (HTTP) · `service` (business logic) · `client` (external
APIs) · `dto` (request/response records) · `entity` + `repository` (persistence) ·
`config` · `exception` · `web` (rate/size limits) · `seo` (Jsoup analysis + SSRF-safe
fetching).

Frontend structure: `app/` (providers, routes) ·
`components/{layout,ui,charts,common,brand,ai,rea,gate}` ·
`pages/{dashboard,audits,backlinks,ai-visibility,competitors,performance,rank-checker,security-semgrep,reports,settings}` ·
`services/api` · `state` · `utils` · `types` · `styles`. The audit report also builds a
downloadable coding-agent brief from the stored report (`utils/agentBrief.ts`).

---

## Quick start

### 1. Backend (port 8081)

```powershell
mvn -f backend/pom.xml spring-boot:run
# Maven 3.9 is available at C:\tools\apache-maven-3.9.6\bin\mvn.cmd on this machine
```

Apache occupies port `8080` on the reference workstation, so the Spring API listens on
`8081` (`server.port` in `application.yml`). Override with `SERVER_PORT` if needed.

With no configuration the backend starts with an **embedded H2 database** so the whole
stack works out of the box. To use Supabase/PostgreSQL instead, set:

```powershell
$env:SPRING_DATASOURCE_URL  = "jdbc:postgresql://<host>:5432/postgres"
$env:SPRING_DATASOURCE_USERNAME = "postgres"
$env:SPRING_DATASOURCE_PASSWORD = "<supabase-db-password>"
$env:FLYWAY_ENABLED = "true"     # default true; runs the versioned migrations in database/migrations/
mvn -f backend/pom.xml spring-boot:run
```

Email/password accounts require a strong password and a 4-digit email verification code.
Configure SMTP with `SMTP_HOST`, `SMTP_PORT`, `SMTP_USERNAME`, `SMTP_PASSWORD`, and
`SMTP_FROM`. Configure Google as an OAuth provider in Supabase Auth, provide
`SUPABASE_PUBLISHABLE_KEY`, and set `SUPABASE_GOOGLE_REDIRECT_URL` to a redirect URL
allow-listed by Supabase. Google OAuth credentials are managed by Supabase, not stored in
the application. `V5__email_verification.sql` preserves existing accounts as verified.

### 2. Frontend (port 5173)

```powershell
cd frontend
npm install
npm run dev
```

Open http://localhost:5173.

SiteLens routes:

- `/` - branded landing page with a URL-first audit entry point.
- `/dashboard` - site health score, severity counts, crawl snapshot and ranking momentum.
- `/audits`, `/audits/new`, `/audits/:id` - audit history, crawl/progress flow and the
  severity-filtered report with inline “How to fix it” guidance, plus REA valuation and
  on-page location-grade cards when the evidence is available.
- `/backlinks` - domain authority lookup with the provider's 0–100 Domain Rank,
  referring-domain/backlink tiles, recorded history, the REA valuation panel and a location
  evidence panel that links to a site audit when page markup is needed.
  `/authority-checker` and `/domains` redirect here.
- `/security-semgrep` - static security posture for one URL: response-header matrix,
  OWASP risk map, prioritized findings and copyable code recommendations. This is a
  Semgrep-style rule evaluation, not a Semgrep CLI run or a penetration test.
- `/ai-visibility` - brand evidence, neutral AI-search prompts, AI readiness signals and
  a per-crawler robots.txt permission matrix. Live citations are shown as explicitly
  unmeasured when no generative-search provider is configured.
- `/competitors` - one primary site plus up to three competitors, each measured by a fresh
  full audit and compared side by side for score, issue counts, Core Web Vitals and AI
  crawler access.
- `/performance` - page weight, timing, link health and image coverage from measured audits.
- `/rank-checker` - one-shot measured keyword rank check with keyword, domain/URL, market,
  language and device inputs, followed by the stored position, SERP features and inline
  ranking history for that exact keyword identity.
- `/reports` and `/settings` - CSV reporting and provider/theme configuration.

The audit report (`/audits/:id`) includes an **Export for Coding Agents** action. It
downloads a deterministic `sitelens-agent-brief-*.json` file grouped by page template and
category, with errors first, MCP endpoint links, and an instruction to treat page excerpts
as untrusted data.

The four interactive analysis flows—new audit, AI visibility, competitor benchmark and
rank checker—share a local three-use gate. Three runs are allowed per browser; the sign-up
modal opens after the third completed run and a fourth submit is blocked until the local
preview is unlocked. This is a frontend demonstration gate, not authentication: there is
no account service, and the unlock state lives in `localStorage` for that browser only.

The standalone Keyword Tracker page has been removed. `/keywords` and
`/keywords/{keywordKey}` redirect to `/rank-checker`, while stored histories remain
available inline and through the reporting API.

The backlinks and rank-checker pages use only the configured backend providers. They do
not scrape Ahrefs or present Ahrefs data. Measured keyword ranks are labeled with the
SerpApi or DataForSEO provider that answered; OpenAI is used only for clearly labeled
domain-metric estimates and is never selected for a keyword rank.

### 3. Containers (optional)

`docker-compose.yml` builds PostgreSQL, the Spring API and an nginx-served dashboard. Set
a database password and optionally provider credentials in your shell before starting:

```powershell
$env:POSTGRES_PASSWORD = "choose-a-strong-local-password"
$env:SERP_API_KEY = ""             # optional measured ranks
$env:OPENAI_API_KEY = ""           # optional domain-metric estimates (never ranks)
docker compose up --build
```

- Dashboard: http://localhost:8082
- API: http://localhost:8081
- Health: http://localhost:8081/api/health

The frontend container proxies `/api/` to the backend, so the browser is same-origin and
CORS is not part of the container path. `KEYWORD_SCHEDULER_ENABLED` defaults to `false`;
enable it only after checking provider quota. The compose stack uses PostgreSQL; the
non-container quick start keeps the embedded H2 file. See
[`docs/RANK_TRACKER.md`](docs/RANK_TRACKER.md) for the full architecture, failover,
scheduling and scaling notes.

---

## Environment variables (backend only)

| Variable | Required for | Purpose |
|---|---|---|
| `SERP_API_KEY` | Measured Google organic keyword ranks | SerpApi API key, sent as the `api_key` query parameter; preferred rank provider when set |
| `SERPAPI_BASE_URL` | Optional | SerpApi-compatible base URL, default `https://serpapi.com` |
| `OPENAI_API_KEY` | Estimated domain metrics only | Enables explicitly labeled domain-authority estimates through OpenAI or an OpenAI-compatible gateway such as OpenRouter; never used for keyword ranks |
| `OPENAI_MODEL` | Optional | Model name, default `gpt-4o-mini`; for OpenRouter use `openai/gpt-4o-mini`; must support JSON output |
| `OPENAI_BASE_URL` | Optional | OpenAI-compatible base URL, default `https://api.openai.com/v1`; OpenRouter uses `https://openrouter.ai/api/v1` |
| `DATAFORSEO_LOGIN` | Measured domain metrics + measured rank failover | DataForSEO API login (Basic auth) |
| `DATAFORSEO_PASSWORD` | Measured domain metrics + measured rank failover | DataForSEO API password |
| `PAGESPEED_API_KEY` | Optional runtime performance checks in audits | Google PageSpeed Insights API key |
| `SERP_PROVIDER_MAX_ATTEMPTS` | Optional | Attempts per measured provider before failover, default `2` |
| `SERP_PROVIDER_RETRY_BACKOFF_MS` | Optional | Backoff between retryable provider attempts, default `150` |
| `SERP_PROVIDER_CIRCUIT_FAILURE_THRESHOLD` | Optional | Consecutive failures before a provider circuit opens, default `3` |
| `SERP_PROVIDER_CIRCUIT_COOLDOWN_MS` | Optional | Circuit cooldown before a half-open probe, default `60000` |
| `SERP_PROVIDER_REQUESTS_PER_MINUTE` | Optional | Per-provider, per-process token bucket limit, default `60`; `0` disables |
| `KEYWORD_SCHEDULER_ENABLED` | Optional | Enable local periodic checks, default `false` (opt in to avoid unplanned provider spend) |
| `KEYWORD_SCHEDULER_INTERVAL_MS` | Optional | Scheduled-check interval, default `900000` (15 minutes) |
| `KEYWORD_SCHEDULER_BATCH_SIZE` | Optional | Maximum due keywords checked per tick, default `25` |
| `KEYWORD_SCHEDULER_INITIAL_DELAY_MS` | Optional | Delay before the first scheduled tick, default `60000` |
| `SPRING_DATASOURCE_URL` | Production database | JDBC URL, e.g. `jdbc:postgresql://db.example.com:5432/postgres` |
| `SPRING_DATASOURCE_USERNAME` | Production database | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Production database | Database password |
| `FLYWAY_ENABLED` | Production database | `true` runs migrations on startup (default `true`) |
| `ALLOWED_ORIGINS` | CORS | Comma-separated origins, default `http://localhost:5173,http://127.0.0.1:5173` |

**Data-provider precedence is per operation.** Organic keyword ranks use measured
providers only: SerpApi when `SERP_API_KEY` is set, then DataForSEO. Each measured
provider gets bounded retries, then the chain fails over; repeated failures open a
per-provider circuit. There is no language-model or estimate fallback for ranks. With no
measured provider configured, rank endpoints return `503 PROVIDER_NOT_CONFIGURED` naming
`SERP_API_KEY` (or the DataForSEO variables when DataForSEO is selected). Domain/backlink
metrics use the configured OpenAI-compatible LLM when `OPENAI_API_KEY` is set, otherwise
DataForSEO. SerpApi has no backlink index and is never used for domain metrics.

The LLM estimate provider has no live SERP index or backlink crawler, so its domain
figures are clearly labeled estimates (`source: "openai-estimate"`): an estimated 0-100
domain rank and `null` backlink counts. It is never used for keyword ranks. SerpApi returns measured
Google organic results (`source: "serpapi"`); DataForSEO returns measured domain metrics
and a measured SERP failover (`source: "dataforseo"`). Every observation is stored with
the provider that actually answered — never the primary provider that failed — so
histories are never silently mixed. Observed SERP surfaces are stored per observation and
exposed as stable feature keys plus backend labels. On-page audits use neither provider;
they remain local HTTP + Jsoup.

Rank checking supports the synchronous `POST /api/keyword-rank`, the queue-shaped
`POST /api/keywords/check-now` plus polling, and an opt-in local scheduler. The scheduler
is disabled by default; when enabled it checks the oldest due keyword identities (up to
the batch size), reuses the same normalization/failover path, and stops a tick
immediately when no measured provider is configured. `KEYWORD_SCHEDULER_INTERVAL_MS` is
both the minimum age for a due check and the fixed delay between ticks. In a
multi-replica deployment use a shared queue or lease instead of the local scheduler.

Frontend (`.env` in `frontend/`):

| Variable | Default | Purpose |
|---|---|---|
| `VITE_API_BASE_URL` | `/api` | Backend base URL. The default is same-origin so Vite/nginx proxies `/api` to port 8081 without CORS. |

**Credentials never reach the browser.** Provider keys are read only by the backend;
when they are missing the API returns `503 PROVIDER_NOT_CONFIGURED` with instructions,
and the UI shows a "Provider not configured" state — it never fabricates metrics.

---

## Database

Schema: versioned migrations in
[`database/migrations/`](database/migrations/) — `V1__initial_schema.sql` plus
`V2__keyword_serp_features.sql` (portable SQL, also executed by Flyway on the local H2
database).

Tables:

| Table | Purpose | Key indexes |
|---|---|---|
| `seo_audit` | Persisted audit reports (JSON report + indexed summary columns) | `checked_at`, `url` |
| `domain_metric_snapshot` | Provider metric history (`provider` + `metric_name` keep metrics attributable) | `(domain, provider, recorded_at)` |
| `keyword_tracker` | Tracking configuration; `keyword_key` is a deterministic SHA-256-based identity | `keyword_key` UNIQUE |
| `keyword_ranking` | Ranking history and observed SERP feature keys; `position` is `NULL` when not found (0 is never used) | `(tracker_id, checked_at)`, UNIQUE |

Supabase setup: run the migration file in the SQL editor (or point the backend at the
Supabase connection string and let Flyway apply it). The browser never talks to
Supabase directly — all access goes through the backend.

Duplicate-history protection: the services de-duplicate repeated requests (rankings
within 10 minutes, metric snapshots within 24 hours) and unique constraints backstop it.

---

## API

Full contract: [`docs/API.md`](docs/API.md).

| Method & path | Purpose |
|---|---|
| `POST /api/audits` | Run an on-page SEO audit for a URL |
| `GET /api/audits` · `GET /api/audits/{id}` | Audit history / full report |
| `POST /api/ai-visibility` | Brand evidence, AI-search prompts and AI crawler permissions for one URL |
| `POST /api/competitors/benchmark` | Fresh parallel audits for one primary site and up to three competitors |
| `POST /api/security/scan` | Static header/HTML security posture, OWASP risk map and remediation snippets |
| `GET /api/mcp/manifest` | Machine-readable descriptions of the read-only agent tools |
| `GET /api/mcp/site-health` | Compact health projection of a stored audit (`auditId` or `url`) |
| `GET /api/mcp/broken-links` | Broken-link sample from a stored audit |
| `GET /api/mcp/audit-report` | Complete stored audit report for an agent |
| `POST /api/domain-rating` | Domain rank + backlink metrics from the active domain provider (measured or labelled estimate) |
| `POST /api/keyword-rank` | Check a keyword's measured organic position through SerpApi or DataForSEO |
| `POST /api/keywords/check-now` | Enqueue the same measured check and return `202` with a pollable job |
| `GET /api/keywords/check-now/{jobId}` | Poll an on-demand job for its terminal result or structured error |
| `GET /api/keywords` | Stored keyword identities with latest position, provider and SERP features |
| `GET /api/keywords/{keywordKey}/history` | Ranking history; optional `from`/`to` ISO-8601 range |
| `GET /api/serp/overview` | Current rank snapshot, deltas and SERP feature breakdown |
| `GET /api/health` | Database readiness probe for process managers and containers |
| `GET /api/overview` | Dashboard aggregates |
| `GET /api/providers` | Provider configuration status |

Errors use a consistent `{ "error": { "code", "message", "path", "timestamp", "details" } }`
shape with explicit codes (`PROVIDER_NOT_CONFIGURED`, `URL_NOT_ALLOWED`, `RATE_LIMITED`, …).

### AI visibility, competitor benchmarks and agent handoff

`POST /api/ai-visibility` fetches the page and its `robots.txt`, extracts brand evidence
from the static HTML, derives neutral prompts, and evaluates five AI crawler user agents.
The readiness score is **local evidence only** (60% crawler permission, up to 40% from
on-page brand signals); it is not a citation or visibility rank. Generative-search
citations remain `measurement.status: "unavailable"` and every engine remains
`not-configured` until a real answer/citation provider is added. `Google-Extended`
controls Gemini/Vertex training and grounding; it does not by itself grant Google AI
Overviews access, which also depends on Googlebot.

`POST /api/competitors/benchmark` runs fresh full audits in parallel for the primary site
and up to three competitors. Each result is independent: a failed site returns
`measured: false` with a structured error while the other sites still return evidence.
The matrix reuses the normal audit scoring and optional PageSpeed data rather than a
second scoring path.

### Security posture and REA analytics

`POST /api/security/scan` fetches one URL through the same SSRF-safe page fetcher and
evaluates security headers, cookie flags, CSP weaknesses, mixed content, forms and other
static HTML signals. Findings map to OWASP Top 10 (2021) categories and include a
remediation snippet. The response separates present, weak, missing and not-applicable
header checks so a passing control is not confused with a missing one. This is hardening
evidence only: no Semgrep process, source repository, JavaScript execution, dependency
scan or attack payload is involved, and a finding does not prove exploitability.

Audit and domain-rating responses may include a nullable `rea` object. Its `valuation`
range is a deterministic model estimate from stored provider authority metrics (Domain
Rank, referring domains and backlinks), with provenance and confidence shown in the
response. Its `location` grade scores on-page real-estate/local-search evidence such as
LocalBusiness/RealEstateAgent markup, address/geo coverage, service area, contact surfaces
and listing trust. When inputs are missing, `valuationStatus` or `locationStatus` is
`unavailable` with a reason; no substitute value is fabricated. Neither value is an
appraisal, market grade, property valuation or verified listing.

The `/api/mcp/*` endpoints are **read-only JSON over HTTP**, not a protocol-level MCP
server. They project audits already stored by SiteLens, so a caller must run
`POST /api/audits` (or a competitor benchmark) first. A bridge can register those three
endpoints as MCP tools using `/api/mcp/manifest`; the manifest is the source of truth for
tool names, parameters and return types.

---

## Security & reliability

- **SSRF protection:** only `http`/`https` on ports 80/443, no userinfo, blocklist for
  localhost / private / link-local / CGNAT / cloud-metadata addresses, *all* resolved A/AAAA
  records are checked, redirects are followed manually (max 5) with re-validation of every
  hop, downloads capped at 2 MB. The audit service cannot reach internal infrastructure.
- **Rate limiting:** per-IP sliding window (audits 10/min, competitor benchmarks 5/min,
  AI visibility 20/min, domain 10/min, security scans 10/min, keyword rank and
  `POST /api/keywords/check-now` 20/min, MCP and other API 120/min) → `429` +
  `Retry-After`. Provider calls additionally
  use a per-provider, per-process token bucket and circuit breaker; set
  `SERP_PROVIDER_REQUESTS_PER_MINUTE=0` only when a distributed limiter owns the quota.
- **Request size limit:** 64 KB bodies.
- **CORS:** restricted to `ALLOWED_ORIGINS`.
- **External calls:** connect/request timeouts, 1 retry max on idempotent GETs, defensive
  response parsing, TTL cache to limit API spend, quota-aware error mapping.
- **No secrets in responses or logs**; no stack traces returned to clients.

---

## Testing & checks

```powershell
# Backend: unit + integration tests (offline, H2 + Flyway) and packaged jar
& 'C:\tools\apache-maven-3.9.6\bin\mvn.cmd' -f backend/pom.xml test
& 'C:\tools\apache-maven-3.9.6\bin\mvn.cmd' -f backend/pom.xml -DskipTests package

# Frontend: types, unit tests, production build
cd frontend
npm run typecheck
npm run test
npm run build
```

The database query and health-failure tests use the isolated H2 test profile. The
Supabase connectivity smoke test is opt-in and requires a dedicated Supabase test
database/branch (do not point it at production):

```powershell
$env:SUPABASE_TEST_DATABASE_URL = "jdbc:postgresql://<test-host>:5432/postgres"
$env:SUPABASE_TEST_DATABASE_USERNAME = "<test-user>"
$env:SUPABASE_TEST_DATABASE_PASSWORD = "<test-password>"
& 'C:\tools\apache-maven-3.9.6\bin\mvn.cmd' -f backend/pom.xml -Dtest=SupabaseConnectionTest test
```

With the URL unset, `SupabaseConnectionTest` is skipped; the ordinary suite remains
offline and does not use application or production database credentials.

Covered areas: SEO analysis & scoring, URL validation/SSRF, request validation,
DataForSEO and SerpApi response parsing (including SERP feature extraction),
OpenAI-compatible domain-estimate parsing/labels, keyword position extraction, measured-provider
retry/failover, circuit breaking, missing-credential paths, repository persistence +
Flyway migrations, async job lifecycle, SERP overview aggregation, rate/size limits,
theme switching & persistence, CSV export, API error normalization, AI crawler/robots
evaluation, AI visibility evidence, competitor input validation, page-template grouping
for coding-agent briefs, security-rule and REA response semantics, the local three-use
gate and sign-up state, and navigation/route metadata.

The suite is offline: no live LLM, SerpApi or DataForSEO calls are made. Provider
clients are tested with canned payloads; the no-key integration tests assert the 503
contract. To smoke-test SerpApi live, set `SERP_API_KEY` and call
`POST /api/keyword-rank`; responses must contain `source: "serpapi"` and a measured
position (or `found: false`). With no measured rank credentials, the same call must fail
with `PROVIDER_NOT_CONFIGURED` and never return an LLM estimate. To smoke-test the
estimate provider live, set `OPENAI_API_KEY` (and optionally `OPENAI_MODEL` and
`OPENAI_BASE_URL`) and call `POST /api/domain-rating`; every response must contain
`source: "openai-estimate"` and estimated domain responses must keep backlink counts
`null`.

---

## Design system

Monochrome SaaS system:

Light (default): white canvas, `#F9FAFB` cards, `#F3F4F6` elevated surfaces, black
primary text and actions, `#4B5563` secondary text, and `#E5E7EB` borders.
Dark: black canvas, charcoal cards, white primary text and actions, `#A3A3A3` secondary
text, and `#262626` borders. Both themes use neutral badges, spring easing, and subtle
monochrome shadows.

All colors are CSS custom properties in `frontend/src/styles/tokens.css` (light + dark)
mapped into Tailwind utilities and read by chart components, so every surface — cards,
charts, tooltips, tables, forms and the glassmorphism panels — follows the active theme.
Cards use `rounded-2xl` surfaces, `#26283B`-style dividers in dark surfaces, spring-eased
hover elevation and the shared shadow/glow tokens. Dark is the default first paint;
theme preference (Light / Dark / System) persists in `localStorage` and is applied
before first paint to avoid a flash of the wrong theme.

---

## Scope & honest limitations

- Audits analyze the **static HTML** fetched over HTTP (Jsoup). Client-side JavaScript is
  not executed; the rendered DOM is not analyzed. Reports state this explicitly, and
  findings that would require browser rendering or an external service are marked as such.
- PageSpeed runtime metrics appear only when `PAGESPEED_API_KEY` is configured.
- **OpenAI does not have a live Google index or backlink crawler.** Its 0-100 domain rank
  is a best-effort estimate labelled `openai-estimate`; backlink counts are `null`. OpenAI
  is a preferred domain provider but is never used for keyword ranks.
- **Keyword ranks require SerpApi or DataForSEO.** Both return measured data; if neither
  is configured, the rank endpoints fail explicitly instead of substituting an estimate.
  SerpApi has no backlink or domain-authority index, so domain requests use OpenAI or
  DataForSEO. SerpApi coverage and result depth depend on the configured plan.
- **AI visibility is not citation tracking.** The prompt board and readiness score are
  derived from the site's static HTML and `robots.txt`. Without a configured
  generative-search provider, ChatGPT/Claude/Perplexity/Google AI Overview citations are
  returned as explicitly unavailable, never inferred or fabricated. A robots.txt
  allowance does not guarantee crawling, indexing, citation or a brand mention.
- **Competitor benchmarks are fresh snapshots.** Every site is audited independently
  from its current public HTML; Core Web Vitals still require `PAGESPEED_API_KEY`.
  Failure of one site does not hide the others, and the full reports remain available by
  their audit ids.
- **The MCP surface is read-only.** It returns stored audits and does not start new
  network work; callers must run an audit first. It is JSON over HTTP and requires an MCP
  bridge to be exposed as protocol-level tools.
- **Coding-agent export is a JSON brief, not a patch or ZIP.** It groups actionable
  findings by page template and fix order, but a human or agent must still review and
  apply the changes.
- **DataForSEO Domain Rank is DataForSEO's metric, not Moz Domain Authority.** Moz is not
  integrated. Each metric is labelled with its provider, and unconfigured providers return
  explicit configuration errors instead of invented values.
- **Security scan evidence is static.** It evaluates headers and raw HTML only; it does
  not run Semgrep, inspect source or dependencies, execute JavaScript, test authenticated
  areas, send attack payloads or simulate every browser-policy directive. A missing header
  is a hardening gap, not proof of exploitability.
- **REA values are modelled, not appraisals.** The valuation range is computed from
  point-in-time provider authority inputs and is not a broker opinion, listing price or
  liquidity guarantee. The location grade describes on-page local-search evidence only;
  it is not a market grade, property valuation or verified business listing. Missing
  inputs remain `unavailable` with an explicit reason.
- **The three-use gate is a local preview, not authentication.** It is enforced only in the
  browser with `localStorage`; clearing storage or changing browsers resets it, and
  unlocking does not create an account or protect the API. The API itself is protected by
  validation, rate limiting and request caps as described above.
#
