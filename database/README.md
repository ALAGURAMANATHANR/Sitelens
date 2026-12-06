# Database

**Plain language:** Where SiteLens stores audits, rankings, domain snapshots, and user accounts.

## Purpose

PostgreSQL 16 (production / Compose / Supabase). Embedded H2 for local `dev` and tests (PostgreSQL compatibility mode).

## Migrations

**Source of truth:** `backend/src/main/resources/db/migration/` (Flyway `V1`–`V6`).

`database/migrations/` holds a partial mirror for manual/docs use — prefer the backend Flyway chain on boot (`FLYWAY_ENABLED=true`).

## Main tables

- `seo_audit` — audit summaries + `report_json`
- Keyword tracker / ranking tables (+ SERP features)
- OpenSEO domain/backlink tables
- `app_user`, refresh / reset / email-verification tables

## Setup

- Compose: service `db` with volume `seo-db-data`, password `POSTGRES_PASSWORD`
- Split deploy: point `SPRING_DATASOURCE_*` at managed Postgres; run API so Flyway applies

## Ops notes

- Keep `JPA_DDL=none` in shared environments
- Backup managed snapshots or `pg_dump` before schema changes
- Do not use H2 for multi-user production
