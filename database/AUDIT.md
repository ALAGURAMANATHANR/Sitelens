# Database layer audit (pre-standardization)

Snapshot of what was found before making `database/migrations/` the Flyway
source of truth. Kept for history; day-to-day workflow is in [README.md](./README.md).

## Migration / SQL files

| Path | Role | Notes |
| --- | --- | --- |
| `database/migrations/V1__initial_schema.sql` | Core product tables | Postgres-safe; H2 PG-mode OK |
| `database/migrations/V2__keyword_serp_features.sql` | `serp_features` column | `ADD COLUMN IF NOT EXISTS` |
| `database/migrations/V3__openseo_analytics.sql` | OpenSEO tables | Portable SQL |
| `database/migrations/V4__authentication.sql` | Auth tables | No seed data |
| `database/migrations/V5__email_verification.sql` | Email verify | `ADD COLUMN` once via Flyway |
| `database/migrations/V6__openseo_organic_domain_metrics.sql` | Organic metrics cols | Portable |
| `backend/src/main/resources/db/migration/V1`–`V6` | **Former** Flyway classpath copies | Were byte-identical; now built from `database/migrations/` |
| `backend/src/main/resources/schema.sql` | **Conflict** | Stale V1+V2 merge; missing V3–V6; removed |

No `data.sql` / seed scripts found.

## Config files

| Path | Finding |
| --- | --- |
| `application.yml` | Flyway on; `ddl-auto` via `JPA_DDL` (default `none`); no explicit `sql.init.mode` |
| `application-dev.yml` | H2 file DB + `MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=POSITION` |
| `application-test.yml` | H2 mem + same PG mode; Flyway enabled |
| `docker-compose.yml` | Postgres 16; Flyway on backend start |
| `backend/.env.example` | Had a filled Postgres URL (easy to misread as required) |
| `backend/pom.xml` | Flyway + PG + H2 deps; no resource copy from `database/` |
| `backend/Dockerfile` | Build context was `./backend` only (could not see `database/`) |

## Entities (JPA) ↔ tables

| Entity | Table | Alignment |
| --- | --- | --- |
| `SeoAuditEntity` | `seo_audit` | OK |
| `DomainMetricSnapshotEntity` | `domain_metric_snapshot` | OK |
| `KeywordTrackerEntity` | `keyword_tracker` | OK |
| `KeywordRankingEntity` | `keyword_ranking` | OK (+ `serp_features`) |
| `OpenSeoDomainOverviewEntity` | `openseo_domain_overview` | OK (V3+V6 cols) |
| `OpenSeoBacklinkMetricsEntity` | `openseo_backlink_metrics` | OK |
| `UserEntity` | `app_user` | OK (+ `email_verified`) |
| `RefreshTokenEntity` | `refresh_token` | OK |
| `PasswordResetTokenEntity` | `password_reset_token` | OK |
| `EmailVerificationCodeEntity` | `email_verification_code` | OK |

## Queries

- Repositories use **JPQL** / derived queries only (no native SQL).
- Pessimistic locks on refresh-token and email-verification lookups (Hibernate → `SELECT … FOR UPDATE`; works on PG and H2).

## Conflicts flagged

1. **Two migration roots** — docs said backend classpath was source of truth; `database/migrations/` was documented as a partial mirror (then fully copied). Target: **`database/migrations/` only**.
2. **`schema.sql`** — diverged (includes `serp_features`, omits auth/OpenSEO); risk of confusion; Spring SQL init must stay off when Flyway is used.
3. **Docker build context** — `./backend` could not package repo-root migrations without a context change.
4. **Docs drift** — `database/README.md`, `docs/DATABASE.md`, `docs/REPO_HYGIENE.md`, `docs/RANK_TRACKER.md` still described the old dual-root model.
5. **No Postgres-only SQL** in V1–V6 (no `JSONB`, `::`, `gen_random_uuid()`, `ILIKE`, etc.). Keep that rule.

## Compatibility settings (required for H2)

```
MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=POSITION
```

`POSITION` is a reserved word in H2; the keyword-ranking column needs `NON_KEYWORDS=POSITION`.
