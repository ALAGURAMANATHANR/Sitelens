# Backend — SiteLens API

**Plain language:** This is the server. It receives requests from the dashboard, audits websites, talks to optional SEO data providers, and saves results in a database.

## Purpose

Spring Boot 3.5 / Java 21 REST API (`com.seoanalytics`).

## Setup

```bash
# Local (H2 via `dev` profile — default)
mvn -f backend/pom.xml spring-boot:run

# Postgres / Supabase
export SPRING_DATASOURCE_URL=jdbc:postgresql://HOST:5432/DB
export SPRING_DATASOURCE_USERNAME=...
export SPRING_DATASOURCE_PASSWORD=...
export FLYWAY_ENABLED=true
mvn -f backend/pom.xml spring-boot:run
```

Compose: see root `docker-compose.yml` (service `backend`; build context is repo root).

**Schema:** Flyway SQL lives in [`../database/migrations/`](../database/migrations/). Maven packages it onto `classpath:db/migration`. Do not add `V*.sql` under `src/main/resources/db/migration/`.

## Responsibilities

- HTTP API under `/api`
- Auth endpoints under `/api/auth` (JWT + optional Google/Supabase)
- SEO features: audits, ranks, domain metrics, AI visibility, security scan, MCP-style projections
- Validation, rate limiting, SSRF-safe page fetch

## Inputs / outputs

- **In:** JSON bodies (see `docs/API.md`), Bearer tokens, refresh cookies
- **Out:** JSON DTOs, `Set-Cookie` for refresh, standard error envelope

## Key packages

| Package | README |
| --- | --- |
| `controller` | HTTP entry |
| `service` | Business logic |
| `seo` | Crawl + analyze |
| `client` | External providers |
| `auth` | JWT / passwords / refresh |
| `web` | Global filters |
| `config` | Security, properties |

## Tests

`mvn -f backend/pom.xml test`
