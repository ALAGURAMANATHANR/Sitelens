# Keyword Rank Checker Architecture

This document describes the keyword-rank slice of SiteLens: how a check
moves from HTTP input to a persisted observation, how measured providers fail over, how
scheduled and on-demand work is bounded, and what the dashboard can honestly display.
It distinguishes what is implemented locally from the production scaling path.

The authoritative endpoint schema is [API.md](API.md). This document is the design and
operations companion.

---

## 1. Scope and invariants

The checker answers one question for a stable identity:

> Where does `targetDomain` rank organically for `keyword`, in one `location`, `language`
> and `device`, at one point in time?

Invariants:

1. **`position` is `null` when the domain is not found.** Position `0` is never a
   sentinel. `found` is stored separately so a missing result remains distinguishable
   from an unknown or failed check.
2. **Every observation names the provider that actually answered.** The provider that
   was tried first is not written if it failed. A SerpApi answer is stored as `serpapi`
   and a DataForSEO answer as `dataforseo`.
3. **Provider series are never mixed.** Deltas are computed only against the previous
   observation from the same measured provider. SerpApi and DataForSEO observations are
   distinct series, and no language-model estimate is used for a new rank check.
4. **A missing credential produces an explicit error, never fabricated data.** The
   service returns `503 PROVIDER_NOT_CONFIGURED` with the missing environment variable
   names.
5. **Caller inputs are preserved.** The normalized keyword, target domain, location,
   language and device are stored and returned; normalization is documented and
   deterministic.
6. **Scheduled checks are opt-in.** A fresh checkout never spends provider quota until
   `KEYWORD_SCHEDULER_ENABLED=true` is set.

Non-goals of the local implementation: authentication, multi-tenant ownership, a
durable job queue, distributed scheduling, and direct HTML scraping. The scaling path for
the first three is described in section 12.

### 1.1 Checker entry points

`/rank-checker` is the one-shot public-checker-style page. It submits the async
`POST /api/keywords/check-now` job, polls the terminal result, and renders the position,
matched URL, provider provenance, SERP features and inline history for that exact
keyword identity. It accepts Ahrefs-style query parameters (`input`, `domain`, `country`,
`device`) as form defaults but never runs a provider lookup automatically; the user must
submit. `country=us` is normalized to the canonical location code before history identity
is computed. The former standalone tracker routes (`/keywords` and
`/keywords/{keywordKey}`) redirect here.

`/authority-checker` renders the same `POST /api/domain-rating` data as `/domains`, with
the provider's metric name preserved. It is not Ahrefs DR and does not claim to be Moz
Domain Authority.

Neither page scrapes Ahrefs. Ahrefs pages are only a reference for the public checker
workflow and input layout. Keyword-rank results come only from measured SerpApi or
DataForSEO responses; OpenAI is not part of the rank path.

---

## 2. Components

```mermaid
flowchart LR
    UI[React dashboard] -->|POST /api/keywords/check-now| C[KeywordsController]
    UI -->|GET /api/keywords/:key/history| C
    UI -->|GET /api/serp/overview| O[SerpOverviewController]
    C --> J[KeywordCheckJobService]
    C --> S[KeywordRankService]
    J -->|bounded executor| S
    SCH[KeywordCheckScheduler] -->|due keyword identities| S
    O --> R[(keyword_ranking)]
    S --> T[(keyword_tracker)]
    S --> R
    S --> F[SerpProviderFailover]
    F --> A[SerpApiClient]
    F --> D[DataForSeoClient]
    A --> P1[SerpApi]
    D --> P2[DataForSEO]
```

| Component | Responsibility |
|---|---|
| `KeywordsController` | Validation, synchronous compatibility endpoint, async submission, polling, history |
| `KeywordCheckJobService` | In-process job registry and lifecycle (`QUEUED` -> `RUNNING` -> terminal) |
| `KeywordCheckScheduler` | Opt-in fixed-delay scan of due keyword identities |
| `KeywordRankService` | Identity normalization, provider lookup, persistence, deltas, history |
| `SerpProviderFailover` | Ordering, retries, circuit breaker, token bucket, provenance |
| `SerpOverviewService` | Read-only aggregation of persisted observations |
| `SerpFeatures` | One stable feature vocabulary across providers, storage and UI |

---

## 3. Keyword identity and data model

### 3.1 Identity

`keywordKey` is derived from the normalized tuple:

```text
normalizedKeyword | normalizedDomain | locationCode | languageCode | DEVICE
```

It is `"k_" + first 16 hex characters of SHA-256`. The same tuple always maps to one
stored keyword identity, so a check is an upsert of that identity plus a new ranking
observation. Changing location, language or device creates a different identity and
therefore a different history.

Normalization is done once in `KeywordRankService.normalize`:

- keyword: trimmed; the original casing is retained for display
- domain: `Domains.normalize` (scheme/path removed, host lowercased)
- location and language: resolved from a supported code or display name
- device: `Desktop` or `Mobile`, accepted case-insensitively

Malformed values are rejected before any provider call or job enqueue.

### 3.2 Tables

| Table | Purpose |
|---|---|
| `keyword_tracker` | Stored keyword identity and `last_checked_at`; `keyword_key` is unique |
| `keyword_ranking` | One observation per tracker and timestamp; unique `(tracker_id, checked_at)` |

`keyword_ranking` stores:

- `position` nullable, `found`, `depth_checked`
- `previous_position`, `change` for the same-provider delta
- `provider`, `serp_features` (comma-separated stable keys)
- the matching result URL/title/snippet when found

Migrations exist in both the canonical PostgreSQL path
(`database/migrations/V2__keyword_serp_features.sql`) and the backend resource path used
by Flyway/H2 (`backend/src/main/resources/db/migration/`). `schema.sql` matches them.

SERP feature storage is deliberately compact and forward-compatible: unknown keys are
preserved, and labels are resolved at read time by `SerpFeatures.label`. The column is
not a normalized child table because feature membership is an observation attribute, not
an entity with its own lifecycle.

---

## 4. Request lifecycle

### 4.1 Synchronous `POST /api/keyword-rank`

Kept for compatibility and for clients that can hold a request open.

```mermaid
sequenceDiagram
    participant Client
    participant Controller
    participant Service
    participant DB
    participant Failover
    participant Provider

    Client->>Controller: POST /api/keyword-rank
    Controller->>Service: check(values)
    Service->>Service: normalize + reject invalid input
    Service->>Provider: organicSerpProvider().isConfigured()
    alt no provider configured
        Service-->>Controller: 503 PROVIDER_NOT_CONFIGURED
    end
    Service->>DB: find or create keyword identity
    Service->>DB: latest observation
    alt same provider and inside dedupe window
        DB-->>Service: cached observation
        Service-->>Client: 200 freshness=cached
    else live check
        Service->>Failover: fetch(...)
        Failover->>Provider: measured chain with retries
        Provider-->>Failover: results + features
        Failover-->>Service: actual provider + attempts
        Service->>DB: insert observation, update identity
        Service-->>Client: 200 freshness=live
    end
```

A dedupe response is returned only when the latest observation came from the same
measured provider and is younger than `app.keyword.dedupe-window-ms` (default 10
minutes). This keeps SerpApi and DataForSEO series from hiding each other. A live provider
call can also be served from that provider's short TTL cache; the response reports
`freshness=cached` in either case while preserving the provider and source labels.

### 4.2 Asynchronous `POST /api/keywords/check-now`

The same validation and check path, but the HTTP call returns before the provider work.

1. `KeywordCheckJobService.submit` calls `normalize` synchronously.
2. A job is registered as `QUEUED`; a snapshot is captured before execution starts.
3. The task is submitted to the bounded `keywordCheckExecutor`
   (2 core / 4 max threads, queue capacity 100).
4. The API returns `202 Accepted` with `Location:
   /api/keywords/check-now/{jobId}` and the `QUEUED` snapshot.
5. The worker transitions to `RUNNING`, then to `SUCCEEDED` with the full
   `KeywordRankResponse`, or to `FAILED` with the structured provider error.
6. `GET /api/keywords/check-now/{jobId}` returns the current view with HTTP `200`,
   including a terminal failure. Clients should stop polling at a terminal status.

Retention is in memory with at most 500 entries; completed jobs are evicted oldest first.
A process restart loses queued and completed jobs. That is acceptable for the local
single-process deployment and is the reason the HTTP contract is queue-shaped: a
production worker can replace the registry without changing clients.

Rejected submissions (for example a full queue) return the normal error envelope with
`500 INTERNAL` and "The rank-check queue is full. Retry shortly." The job is marked
failed in the registry but the submitter receives the error directly.

### 4.3 Scheduled checks

`KeywordCheckScheduler` is active only when
`KEYWORD_SCHEDULER_ENABLED=true`. It uses a fixed delay after each completed tick.

Policy:

- scan stored keyword identities ordered by `last_checked_at` ascending, `NULL` first
- an identity is due when `last_checked_at` is older than
  `KEYWORD_SCHEDULER_INTERVAL_MS` or is `NULL`
- attempt at most `KEYWORD_SCHEDULER_BATCH_SIZE` due identities per tick
- stop the tick immediately on `PROVIDER_NOT_CONFIGURED`, because every remaining
  keyword would fail identically and generate noise
- one scheduler thread; checks run synchronously within the tick

The scheduler calls `KeywordRankService.check`, so deduplication, provider provenance,
feature persistence and delta rules are identical to an on-demand check. It does not
create `KeywordCheckJobService` jobs; there is no job id for a scheduled run.

Recommended production configuration:

- interval aligned to the plan's provider quota and to the reporting cadence
- batch size small enough that one tick fits inside the interval
- enable only one scheduler owner across replicas, or move to a shared queue and lease

This local scheduler is not a distributed scheduler. With multiple application nodes,
each node would inspect the same table and duplicate provider spend. The production
replacement is a durable job table or queue with a lease/visibility timeout.

---

## 5. Validation and failure boundaries

| Boundary | Check | Failure |
|---|---|---|
| Request body | Bean Validation annotations | `400 INVALID_REQUEST` with `details.fields` |
| Keyword/domain | trim, non-blank, domain normalization | `400 INVALID_REQUEST` |
| Location/language | supported code or name | `400 INVALID_REQUEST`, lists supported values |
| Device | `Desktop` or `Mobile` | `400 INVALID_REQUEST`, lists supported values |
| History range | `from <= to` | `400 INVALID_REQUEST` |
| Async submit | normalization before enqueue | `400 INVALID_REQUEST` (no job created) |
| Provider configuration | required properties present | `503 PROVIDER_NOT_CONFIGURED` |
| Provider call | timeout, quota, malformed payload | mapped provider code; measured failover first, never an estimate |
| Job execution | unexpected runtime failure | terminal `FAILED` with generic `INTERNAL`; details logged with the job id |

Provider failures are aggregated by the failover layer. `details.attempts` lists each
provider attempted, whether it succeeded, the error code and duration. The aggregate code
is `PROVIDER_QUOTA_EXCEEDED` when every attempt was quota/rate limited,
`PROVIDER_TIMEOUT` when every attempt timed out, otherwise `PROVIDER_ERROR`.

---

## 6. Provider routing and failover

### 6.1 Precedence

| Operation | Order |
|---|---|
| Organic SERP | SerpApi (measured) -> DataForSEO (measured); no estimate fallback |
| Domain/backlink metrics | OpenAI -> DataForSEO; SerpApi is never eligible |

When no organic provider is configured, the router selects the SerpApi client so the
error names `SERP_API_KEY`, the first measured provider an operator can enable. If only
DataForSEO is selected, the error names its login/password variables instead. No value is
invented.

### 6.2 Measured failover

For each configured measured provider, in order:

1. If its circuit is open, record `CIRCUIT_OPEN` and move on.
2. Acquire a token from its per-instance token bucket. If unavailable, record
   `RATE_LIMITED` and move on.
3. Call the provider up to `SERP_PROVIDER_MAX_ATTEMPTS` times.
4. Retry only timeout, upstream-fetch and provider-error codes; do not retry quota or
   invalid-request failures.
5. On success, return the value with the actual provider key/name/source, a
   `fallbackUsed` flag and the attempt list.
6. On final failure, count one circuit failure and move to the next provider.

Circuit state is per provider and per process:

- closed: requests allowed
- open after `SERP_PROVIDER_CIRCUIT_FAILURE_THRESHOLD` failed providers (not individual
  retry attempts)
- after `SERP_PROVIDER_CIRCUIT_COOLDOWN_MS`, one half-open probe is allowed; success
  closes the circuit, failure re-opens it

The token bucket capacity and refill are both `SERP_PROVIDER_REQUESTS_PER_MINUTE`; zero
disables the local limit. It is a spend guard, not a contractual provider quota.

### 6.3 No estimate fallback

Keyword rankings are measured data only. OpenAI is not a SERP index and is never called
from the rank path, even when no measured provider is configured or all measured
providers fail. In those cases the aggregate provider error is returned.

Historical `openai-estimate` rows written before this rule are still returned for
provenance. They are never used as the previous-position baseline for a new measured
observation.

### 6.4 SERP features

Both measured clients extract surfaces and normalize them through `SerpFeatures`:

`featured_snippet`, `knowledge_panel`, `local_pack`, `people_also_ask`, `image_pack`,
`video`, `top_stories`, `shopping`, `sitelinks`, `ai_overview`, `answer_box`,
`rich_snippet`, `news`, `discussions`, `related_searches`.

The parser owns provider-specific aliases; consumers never reinterpret raw provider
payloads. Feature keys are stored with the observation and returned with list, history,
detail and overview responses.

---

## 7. Rate limiting and concurrency

Three independent layers apply:

| Layer | Scope | Default |
|---|---|---|
| HTTP per-IP sliding window | Anonymous API clients | check-now POST 20/min; other API 120/min |
| Provider token bucket | Per measured provider, per process | 60 requests/min; `0` disables |
| Async executor | In-process rank-check work | 2 core, 4 max, queue 100 |

The HTTP limiter returns `429 RATE_LIMITED` with `Retry-After`. Provider token exhaustion
is not a client rate-limit error by itself; it participates in failover and may end as a
provider error. The async executor bounds memory and thread use but does not bound
provider spend by itself.

For multiple replicas, replace the per-IP map and provider bucket with a shared limiter
(Redis or the API gateway), and replace the in-process executor with a shared queue. A
local limiter multiplied by replicas can exceed the provider plan.

---

## 8. Proxy rotation

**Current implementation:** no proxy rotation. SerpApi and DataForSEO are paid HTTP APIs;
the backend sends authenticated requests directly with configured timeouts. Adding
proxies to API calls would add cost and failure modes without changing the provider's
view of the request.

If a direct-scraping collector is added later, proxy rotation belongs in that collector,
not in `KeywordRankService`:

1. Keep a proxy pool keyed by provider/region, with health, last failure, success rate,
   in-flight count and cooldown.
2. Select proxies with weighted least-in-flight, excluding open circuits.
3. Bind one keyword check to one proxy for the whole SERP fetch; rotate only after a
   retryable transport failure, not between paginated requests.
4. Cap concurrency per proxy and per target domain; apply a global token bucket above
   the pool.
5. Quarantine authentication failures, block pages and repeated timeouts separately;
   distinguish rotating proxies from sticky sessions.
6. Never log proxy credentials. Persist only an opaque proxy id and health state.
7. In a multi-node deployment, keep proxy leases in a shared store so two nodes do not
   overuse the same egress.

Until that collector exists, document the direct-API path honestly rather than implying
proxy support that is not present.

---

## 9. Errors, logging and provenance

### 9.1 Client errors

All HTTP failures use:

```json
{
  "error": {
    "code": "PROVIDER_NOT_CONFIGURED",
    "message": "SerpApi is not configured.",
    "path": "/api/keywords/check-now",
    "timestamp": "2026-10-15T09:30:00Z",
    "details": {
      "provider": "serpapi",
      "missingProperties": ["SERP_API_KEY"],
      "howToFix": "Check SERP_API_KEY on the backend and restart the service."
    }
  }
}
```

Async terminal failures carry the same `code`, `message` and `details` inside the job's
`error` object. The polling response is still `200`; the status is the job state.

### 9.2 Logging

The rank service logs lifecycle facts, not credentials or full provider payloads:

- `Keyword ranking stored keywordKey= position= found= provider= fallback= estimated=` (the `estimated` field is retained for legacy rows; new measurements log `false`)
- `Keyword ranking reused keywordKey= provider= checkedAt=`
- `serp-provider failed provider= attempt= code= durationMs=`
- `serp-provider circuit_open provider=`
- `serp-provider exhausted providers= attempts=`
- `Keyword check job failed jobId= keywordKey=`
- `scheduled keyword checks completed attempted= succeeded= batchSize=`

The API key, Basic-auth password and Authorization header are never logged. Provider
attempt details expose provider keys, codes and durations only.

### 9.3 Provenance fields

| Field | Meaning |
|---|---|
| `provider` | Display name of the provider that produced the latest observation |
| `source` | `serpapi` or `dataforseo`; legacy history may contain `openai-estimate` |
| `fallbackUsed` | The answer came from later in the chain, not the first configured measured provider |
| `freshness` | `live` for a new provider response; `cached` for a dedupe-window or provider TTL-cache reuse |
| `serpFeatures` | Stable keys plus backend labels observed on that results page |

---

## 10. API summary

| Method and path | Behavior |
|---|---|
| `POST /api/keyword-rank` | Synchronous check; `200` with the full result |
| `POST /api/keywords/check-now` | Validate, enqueue, `202` plus `Location` |
| `GET /api/keywords/check-now/{jobId}` | `QUEUED`, `RUNNING`, `SUCCEEDED` or `FAILED` |
| `GET /api/keywords` | Latest observation per stored keyword identity |
| `GET /api/keywords/{keywordKey}/history?from=&to=` | Inclusive ISO-8601 range, oldest first |
| `GET /api/serp/overview?keywordKey=&domain=` | Read-only aggregate and feature breakdown |
| `GET /api/providers` | Provider configuration and active provider labels |
| `GET /api/health` | Bounded database readiness check; `503` when the database is down |

See [API.md](API.md) for field-level schemas and examples.

---

## 11. Dashboard behavior

The standalone Keyword Tracker page and keyword-detail page were removed. The React
dashboard now uses the rank-checker workflow and reporting endpoints:

- **Keyword Rank Checker (`/rank-checker`)**: keyword, domain/URL, market, language and
  device inputs; submits `POST /api/keywords/check-now`, then polls the job endpoint until
  a terminal state. It renders the latest position, previous position, delta, result
  URL/title/snippet, provider/fallback labels, SERP features and inline ranking history.
- **Legacy URLs**: `/keywords` and `/keywords/{keywordKey}` redirect to `/rank-checker`.
  Stored history remains available inline and through the reporting API.
- **Reports page**: reads `GET /api/keywords` and
  `GET /api/keywords/{keywordKey}/history` for persisted keyword histories and CSV export.
- **Overview page**: audit, domain and keyword summary widgets use `GET /api/overview`
  and `GET /api/serp/overview`; recent keyword activity links back to a prefilled
  `/rank-checker` form.
- **Provider states**: when no measured rank provider is configured, the page shows the
  configuration notice instead of fabricated metrics. An OpenAI-only setup still cannot
  run a keyword rank and is reported that way.

UI rules:

- Distinguish **Not checked** (no observation) from **Not found** (observed, absent from
  the checked depth). Never render a missing position as `0`; charts use gaps.
- Keep provider/source labels visible on charts and rows. SerpApi and DataForSEO points
  are distinct measured series; legacy estimate rows remain labeled if they appear.
- Show a terminal job failure with its structured code and retry guidance.
- The rank checker shows history for the exact keyword identity; changing market,
  language or device intentionally switches to a different history.

---

## 12. Deployment, scaling and operations

### 12.1 Local

```powershell
# Backend: H2 file database, API on 8081
& 'C:\tools\apache-maven-3.9.6\bin\mvn.cmd' -f backend/pom.xml spring-boot:run

# Frontend: Vite on 5173
cd frontend
npm ci
npm run dev
```

Health check:

```powershell
Invoke-RestMethod http://localhost:8081/api/health
```

### 12.2 Containers

The repository includes:

- `backend/Dockerfile` - multi-stage Maven build, non-root runtime, `/api/health` probe
- `frontend/Dockerfile` - Vite build served by nginx, `/api/` proxied to the backend
- `docker-compose.yml` - PostgreSQL, backend and frontend on a private network

The frontend is exposed on host port `8082` to avoid the Apache instance that occupies
`8080` on the reference workstation. Override the mapping if your host differs.

Health checks:

- PostgreSQL: `pg_isready`
- backend: `GET /api/health` (database connectivity)
- frontend: `GET /` on nginx

The backend health endpoint intentionally does not report provider credentials. Use
`GET /api/providers` for an operator-facing configuration view; do not use it as a
liveness probe because a missing credential is a valid deployment state for audits.

### 12.3 Production scaling path

| Local | Production |
|---|---|
| In-memory job registry | Durable job table or queue (Redis/BullMQ, SQS, Postgres `SKIP LOCKED`) |
| `ThreadPoolTaskExecutor` | Worker pool with visibility timeout and retries |
| Single `@Scheduled` process | Distributed scheduler with a lease, or queue-delayed jobs |
| Per-IP map | Gateway/Redis rate limiter |
| Per-process provider bucket | Shared token bucket per provider/account |
| H2 file | Managed PostgreSQL with backups and connection pooling |
| In-memory circuit state | Shared health state per provider |

A production job record should contain the normalized request, attempts, timestamps,
terminal result/error and a lease owner. Workers must be idempotent: a retried job may
insert a duplicate observation unless the unique `(tracker_id, checked_at)` constraint or
an explicit dedupe key is honored. Within one process the rank service also serializes
checks for the same `keywordKey` with fixed lock stripes, which prevents two requests from
racing to create the same keyword identity or a same-second observation. A multi-replica
deployment still needs a distributed lease or database upsert; the local lock is not a
substitute.

### 12.4 Monitoring

Minimum signals:

- HTTP request rate, latency and error rate by route/status
- job submissions, queue depth, running count, terminal success/failure and age
- provider calls, retries, failovers, circuit state and remaining quota
- scheduled ticks attempted/succeeded/skipped and tick duration
- database connection health and Flyway state
- cache hit/miss for dedupe and provider TTL caches

Alert on sustained provider failure, circuit-open duration, scheduler tick duration
approaching the interval, queue age and database health failures. Do not alert on a
single provider fallback; that is expected behavior when the primary is rate-limited.

### 12.5 Docker environment

Use environment variables from `backend/.env.example`; never bake keys into images.
The compose file passes `SPRING_DATASOURCE_*`, `FLYWAY_ENABLED`, `ALLOWED_ORIGINS` and
the scheduler flags. Provider credentials are intentionally blank in the checked-in
example.

---

## 13. Testing and limitations

Automated coverage is offline:

- provider parsing for SerpApi/DataForSEO, including feature extraction and SerpApi
  `displayed_link` fallback when Google returns relative `/goto?url=` result links
- failover, retry, circuit breaking, token bucket and measured-only routing
- keyword normalization, missing positions, same-provider deltas and history provenance
- async job lifecycle, including the no-credential terminal error
- SERP overview aggregation and empty-state behavior
- Flyway/H2 persistence of `serp_features` and inclusive date ranges

Live-provider verification requires real SerpApi or DataForSEO credentials and is not
claimed by the test suite. With no measured credentials, `check-now` still returns `202`,
then a terminal `FAILED` job with `PROVIDER_NOT_CONFIGURED`; the synchronous endpoint
returns `503`. OpenAI credentials alone never make a rank check succeed.

Known limitations:

- the local scheduler and job registry are single-process only
- no authentication or tenant isolation
- no direct scraping, browser rendering or proxy pool
- keyword ranks require SerpApi or DataForSEO; OpenAI provides domain estimates only
- provider result depth and feature coverage depend on the provider plan
- the dashboard does not implement server-side pagination for stored keyword histories
