# SiteLens — code details (master architecture guide)

**Audience:** developers and client operators.  
**Scope:** what ships in this repository — how requests run, how data moves, and how pieces connect.

Plain-language summary: SiteLens is an SEO workspace. A React dashboard talks to a Spring Boot API. The API audits public web pages, stores results in a database, and optionally calls external providers for measured rankings, domain metrics, and performance. Authentication exists for accounts; most SEO tools are still publicly callable today.

Related docs already in-repo: [`API.md`](./API.md) (HTTP contract), [`AUTH.md`](./AUTH.md),
[`DATABASE.md`](./DATABASE.md), [`SECURITY.md`](./SECURITY.md), [`HANDOFF.md`](./HANDOFF.md),
[`RANK_TRACKER.md`](./RANK_TRACKER.md), root [`README.md`](../README.md) (quick start).

---

## 1. System map

```
Browser (React SPA :5173 / nginx :8082)
    │  /api/*  (same-origin proxy in dev & Compose)
    ▼
Spring Boot API (:8081)
    ├── Filters: size limit → rate limit → JWT filter → controllers
    ├── Services: audits, ranks, domain metrics, auth, …
    ├── seo/: UrlGuard + PageFetcher + SeoAnalyzer + scoring
    ├── client/: SerpApi · DataForSEO · OpenAI · PageSpeed (+ TtlCache)
    └── JPA/Flyway (SQL from database/migrations/) → PostgreSQL 16 (prod) or H2 (local `dev`)
```

| Layer | Role |
| --- | --- |
| Frontend | UI only; never stores provider secrets |
| Controllers | HTTP validation (`@Valid`), status codes |
| Services | Business rules, orchestration, persistence |
| Clients | External HTTP APIs + in-memory TTL cache |
| seo package | SSRF-safe fetch + static HTML analysis |
| Database | Audits, rankings, domain snapshots, auth tables |

---

## 2. End-to-end request flows

### 2.1 Generic API request

1. Browser calls `/api/...` (Vite proxy or nginx → backend `:8081`).
2. `RequestSizeLimitFilter` rejects oversized bodies.
3. `RateLimitFilter` applies per-IP buckets (when enabled).
4. `JwtAuthenticationFilter` reads `Authorization: Bearer` if present (does not require it for public routes).
5. Controller binds JSON → Bean Validation.
6. Service executes; errors become `ApiErrorResponse` via `GlobalExceptionHandler`.

### 2.2 Site audit (`POST /api/audits`) — **works without provider keys**

1. Validate absolute `http(s)` URL.
2. `UrlGuard` blocks private/metadata hosts (SSRF).
3. `PageFetcher` retrieves HTML (size/time limits, redirect re-validation).
4. `SeoAnalyzer` emits findings; optional `PageSpeedClient` if `PAGESPEED_API_KEY` set.
5. `SeoScoringService` weights severities → site health score.
6. Persist `seo_audit` (summary columns + `report_json`); return `AuditResponse`.

### 2.3 Keyword rank (`POST /api/keyword-rank`) — **needs measured SERP provider**

1. Validate keyword, domain/URL, market, device.
2. `SeoProviderRouter` selects SerpApi → DataForSEO failover (`SerpProviderFailover`). **OpenAI is never used for ranks.**
3. Results cached briefly (`app.cache.serp-seconds`); persisted to keyword tracker/ranking tables.
4. Optional async job path + **optional** scheduler (`KEYWORD_SCHEDULER_ENABLED`, default `false`).

### 2.4 Domain / backlink metrics

1. Router prefers OpenAI (labeled **estimates**) then DataForSEO (**measured** when configured).
2. SerpApi is not used for backlinks.
3. Snapshots stored; UI must show provider attribution.

### 2.5 Authentication (current behavior)

| Piece | Behavior today |
| --- | --- |
| Register / verify / login / refresh / logout / password reset | Implemented under `/api/auth` |
| Access JWT | ~15 minutes, Bearer (browser memory only) |
| Refresh | HttpOnly cookie, rotated, path `/api/auth` |
| Google | Optional via Supabase (`GET /api/auth/google` + JWKS verify) |
| `/api/auth/me` | Requires authentication |
| Product SEO endpoints | **JWT required** (`.anyRequest().authenticated()`); `/api/health` public |
| Frontend | `AuthProvider` + `/login` `/register` `/verify-email`; `RequireAuth` wraps workspace |

#### Planned / Roadmap (not shipped)

- Per-user ownership / quotas on audits and ranks (multi-tenant rows).
- Optional server-enforced free tier (never browser-only).

---

## 3. Data: fetch, transform, cache, persist

| Concern | Mechanism |
| --- | --- |
| Fetch pages | `PageFetcher` + `UrlGuard` |
| Transform | Analyzer → findings → score → DTOs (Jackson) |
| Cache | In-process `TtlCache` (SERP / backlinks / PageSpeed TTLs) |
| Persist | Spring Data JPA; Flyway `V1`–`V6` from `database/migrations/` |
| Errors | `ErrorCode` + JSON `{ error: { code, message, path, … } }` |
| External | SerpApi, DataForSEO, OpenAI-compatible LLM, Google PageSpeed |

**Edge cases**

- Provider missing → `PROVIDER_NOT_CONFIGURED` with setup hint (UI shows `ProviderNotice`).
- Rank not in depth → `null` position (charts show gaps, not fake zeros).
- Email verification required before login; reset/request responses avoid user enumeration.
- H2 used when `SPRING_DATASOURCE_URL` is unset (`dev` profile, PostgreSQL-compatible mode) — fine locally, not for shared production.
- Schema changes: add `V{n}__….sql` under `database/migrations/` only; never edit applied versions on shared DBs.

---

## 4. Component & service interactions

```
Landing / pages → services/api/client.ts → endpoints.ts
       → Controllers → Services → (seo | client | repositories)
AppShell + routes.tsx wrap authenticated workspace pages
AuthGatekeeper wraps interactive tools (local limit only)
```

Notable dependencies: CORS `ALLOWED_ORIGINS`; Compose wires `SPRING_DATASOURCE_*` to `db`; frontend `VITE_API_BASE_URL` defaults to `/api`.

---

## 5. Deployment topologies

### A. Docker Compose (self-hosted)

`docker-compose.yml`: Postgres 16 + backend + nginx frontend.  
Set `POSTGRES_PASSWORD`; optional provider keys on the backend service.  
Dashboard `:8082`, API `:8081`.

### B. Split deployment

1. Managed Postgres/Supabase → set `SPRING_DATASOURCE_*`, `FLYWAY_ENABLED=true`.
2. Host API (JVM) with env secrets; never bake keys into images.
3. Host static UI (CDN/nginx) with `/api` reverse-proxy to the API.
4. Align `ALLOWED_ORIGINS` with the real UI origin; use HTTPS so refresh cookies (`Secure`) work.

### Local without Docker

- Backend: `mvn -f backend/pom.xml spring-boot:run` (`dev` → H2).
- Frontend: `npm ci && npm run dev` (proxy `/api` → `:8081`).

---

## 6. Providers — required vs optional

| Provider | Env | Required for | Optional / notes |
| --- | --- | --- | --- |
| _(none)_ | — | On-page audits, static security scan, health | Core HTML audit works offline of paid APIs |
| SerpApi | `SERP_API_KEY` | Measured keyword ranks (primary) | First organic provider |
| DataForSEO | `DATAFORSEO_LOGIN` / `PASSWORD` | Rank failover; measured domain metrics | Used when SerpApi fails / for metrics |
| OpenAI-compatible | `OPENAI_API_KEY` | Estimated domain metrics only | **Never** for ranks; label as estimates in UI |
| PageSpeed Insights | `PAGESPEED_API_KEY` | Extra runtime metrics on audits | Audits work without it |
| SMTP | `SMTP_*` | Email verification / password reset mail | Auth register still creates users; mail delivery needs SMTP |
| Supabase Auth | `SUPABASE_*` | Google OAuth | Email/password JWT works without it |

---

## 7. Keyword scheduler (optional)

Default: **off** (`KEYWORD_SCHEDULER_ENABLED=false`).

To enable safely:

1. Configure a measured SERP provider first.
2. Set `KEYWORD_SCHEDULER_ENABLED=true`.
3. Tune `KEYWORD_SCHEDULER_INTERVAL_MS`, `BATCH_SIZE`, `INITIAL_DELAY_MS`.
4. Watch provider rate limits (`SERP_PROVIDER_REQUESTS_PER_MINUTE`).
5. Prefer a single API instance when the scheduler is on (in-memory coordination).

---

## 8. Environment variables (reference)

**Never commit real `.env` files.** Use examples / shell / secret managers. Frontend may only use non-secret `VITE_*`.

### Database & server

| Variable | Purpose |
| --- | --- |
| `SERVER_PORT` | API port (default 8081) |
| `SPRING_DATASOURCE_URL` / `USERNAME` / `PASSWORD` | PostgreSQL 16 (leave URL blank → H2 in `dev`) |
| `FLYWAY_ENABLED` | Run migrations from `database/migrations/` (default true) |
| `JPA_DDL` | Keep `none` in shared envs |
| `POSTGRES_PASSWORD` | Compose DB only |
| `ALLOWED_ORIGINS` | CORS allow-list |

### Auth & mail

| Variable | Purpose |
| --- | --- |
| `APP_JWT_SECRET` | Base64 secret (≥32 decoded bytes in prod) |
| `SMTP_HOST` `SMTP_PORT` `SMTP_USERNAME` `SMTP_PASSWORD` `SMTP_FROM` | Mail |
| `SUPABASE_URL` `SUPABASE_PUBLISHABLE_KEY` `SUPABASE_SECRET_KEY` `SUPABASE_JWKS_URL` `SUPABASE_GOOGLE_REDIRECT_URL` | Google OAuth |

### Providers & jobs

| Variable | Purpose |
| --- | --- |
| `SERP_API_KEY` `SERPAPI_BASE_URL` | SerpApi |
| `DATAFORSEO_LOGIN` `DATAFORSEO_PASSWORD` | DataForSEO |
| `OPENAI_API_KEY` `OPENAI_MODEL` `OPENAI_BASE_URL` | LLM estimates |
| `PAGESPEED_API_KEY` | PageSpeed |
| `SERP_PROVIDER_*` | Failover / circuit / RPM |
| `KEYWORD_SCHEDULER_*` | Optional background rank refresh |

### Frontend

| Variable | Purpose |
| --- | --- |
| `VITE_API_BASE_URL` | API prefix (default `/api`) |

### CI

GitHub Actions (`.github/workflows/ci.yml`) runs `security-check`, `check-migrations`, Maven tests, and frontend `npm ci` / typecheck / test / build. No production provider secrets are required for CI.

---

## 9. Module README index

| Doc | Area |
| --- | --- |
| [`backend/README.md`](../backend/README.md) | API service |
| [`database/README.md`](../database/README.md) | Schema / migrations |
| [`frontend/README.md`](../frontend/README.md) | SPA |
| Package READMEs under `backend/.../{auth,client,controller,service,seo,web,config,entity,repository,exception}/` | Backend layers |
| Feature READMEs under `frontend/src/pages/*/` | Product screens |
| [`frontend/src/app/README.md`](../frontend/src/app/README.md), [`components`](../frontend/src/components/README.md), [`services`](../frontend/src/services/README.md) | Frontend layers |

---

## 10. Out of scope for this handoff pack

Internal experiments, unmerged PR-only guides, and anything not wired into the shipped runtime are omitted. Focus remains on runnable paths, data flow, and maintenance.
