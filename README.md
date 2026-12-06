# SiteLens

**ANALYZE · OPTIMIZE · RANK**

SEO audits and performance analytics for teams. React dashboard + Spring Boot API.
On-page audits work out of the box; measured ranks and domain metrics need provider keys.

## Stack

| Layer | Tech |
| --- | --- |
| Frontend | React 18, TypeScript, Vite, Tailwind |
| Backend | Java 21, Spring Boot 3.5, Flyway |
| Database | PostgreSQL 16 + Flyway (`database/migrations/`) · H2 when no datasource URL |
| Optional providers | SerpApi, DataForSEO, OpenAI (estimates only), PageSpeed |

## Quick start

**Backend** (port `8081`, embedded H2 by default):

```bash
mvn -f backend/pom.xml spring-boot:run
```

**Frontend** (port `5173`, proxies `/api` → backend):

```bash
cd frontend && npm ci && npm run dev
```

**Docker Compose** (Postgres + API + nginx UI on `8082`):

```bash
export POSTGRES_PASSWORD='choose-a-strong-password'
docker compose up --build
```

Copy [`.env.example`](.env.example) / [`backend/.env.example`](backend/.env.example) for configuration. Never commit real `.env` files.

### Postgres instead of H2

Leave `SPRING_DATASOURCE_URL` unset for embedded H2 (PostgreSQL-compatible Flyway SQL).
For PostgreSQL 16 / Supabase:

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://HOST:5432/DB'
export SPRING_DATASOURCE_USERNAME='...'
export SPRING_DATASOURCE_PASSWORD='...'
export FLYWAY_ENABLED=true
export JPA_DDL=none
mvn -f backend/pom.xml spring-boot:run
```

Schema changes: add `V{n}__….sql` under [`database/migrations/`](database/migrations/) only. See [`database/README.md`](database/README.md).

## What you get

- **Site audits** — HTML crawl, findings, health score (no paid keys required)
- **Rank checker** — measured Google positions (needs SerpApi and/or DataForSEO)
- **Backlinks / authority** — provider-attributed metrics (measured or labeled estimates)
- **AI visibility, competitors, performance, security posture, reports**

Auth: register/login under `/api/auth`. Product SEO APIs require a Bearer access JWT; the UI keeps the token in memory and refreshes via the HttpOnly cookie. `/api/health` stays public.

## Repository

```
├── docs/code-details.md    # Architecture, flows, env, providers
├── docs/API.md             # HTTP contract
├── docs/RANK_TRACKER.md    # Rank-checker ops
├── database/migrations/    # Canonical Flyway SQL (PostgreSQL 16 + H2-compatible)
├── backend/                # Spring Boot API
├── frontend/               # React SPA
├── docker-compose.yml
└── .github/workflows/ci.yml
```

Module READMEs live next to the code (`backend/`, `frontend/src/`, `database/`).

## Docs

| Doc | Use when |
| --- | --- |
| [`docs/code-details.md`](docs/code-details.md) | How the system runs end-to-end |
| [`docs/API.md`](docs/API.md) | Endpoint contract & limits |
| [`docs/AUTH.md`](docs/AUTH.md) | JWT / registration / sessions |
| [`docs/DATABASE.md`](docs/DATABASE.md) | Postgres, Flyway, deploy |
| [`docs/SECURITY.md`](docs/SECURITY.md) | Validation, secrets, rate limits |
| [`docs/HANDOFF.md`](docs/HANDOFF.md) | Client transfer checklist |
| [`docs/REPO_HYGIENE.md`](docs/REPO_HYGIENE.md) | `main`-only; ignore build/runtime junk |
| [`docs/README.md`](docs/README.md) | Full docs index |
| [`backend/README.md`](backend/README.md) | API setup |
| [`frontend/README.md`](frontend/README.md) | UI setup |

## Honest defaults

- Ranks are **measured** (SerpApi/DataForSEO) — never invented by an LLM.
- OpenAI values are **estimates** and must be labeled as such.
- Audits analyze **static HTML** (no JS execution).
- Missing evidence is returned as unavailable — not fabricated.

Full caveats: [`docs/API.md`](docs/API.md).
