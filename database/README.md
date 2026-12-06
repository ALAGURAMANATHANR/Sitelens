# Database — PostgreSQL 16 + Flyway (SQL-first)

**Plain language:** SiteLens stores audits, rankings, domain snapshots, and accounts
in a relational SQL database. Production uses **PostgreSQL 16**. Local `dev` (when
`SPRING_DATASOURCE_URL` is unset) uses **embedded H2** in PostgreSQL-compatibility
mode so the same migration SQL runs everywhere.

## Source of truth

```
database/migrations/
  V1__initial_schema.sql
  V2__keyword_serp_features.sql
  V3__openseo_analytics.sql
  V4__authentication.sql
  V5__email_verification.sql
  V6__openseo_organic_domain_metrics.sql
```

| Rule | Detail |
| --- | --- |
| Naming | `V<n>__snake_case_description.sql` (Flyway versioned) |
| Engine | Write **PostgreSQL-safe SQL** that also runs on H2 `MODE=PostgreSQL` |
| Apply | Spring Boot Flyway on startup (`FLYWAY_ENABLED=true`, default) |
| Package | `backend/pom.xml` copies these files → `classpath:db/migration` |
| Do not | Commit `V*.sql` under `backend/src/main/resources/db/migration/` |
| Do not | Use Hibernate `ddl-auto=update` in shared environments (`JPA_DDL=none`) |
| Do not | Add Postgres-only syntax (`JSONB`, `::casts`, `gen_random_uuid()`, `ILIKE`, …) |

Pre-change audit notes: [AUDIT.md](./AUDIT.md). Layout CI check: `./scripts/check-migrations.sh`.

## Local vs production

| Environment | Engine | How schema is applied |
| --- | --- | --- |
| Local (`mvn spring-boot:run`, default `dev`) | H2 file `./data/seo-platform` | Flyway from packaged migrations |
| Tests (`@ActiveProfiles("test")`) | H2 in-memory | Same Flyway chain |
| Docker Compose | **PostgreSQL 16** (`postgres:16-alpine`) | Flyway when backend starts |
| Supabase / managed PG | **PostgreSQL** | Set `SPRING_DATASOURCE_*`; Flyway on API boot |

### H2 compatibility flags (required)

```
MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=POSITION
```

`NON_KEYWORDS=POSITION` is required: `keyword_ranking.position` collides with H2’s
`POSITION` function. See `application-dev.yml` / `application-test.yml`.

### Switching to PostgreSQL locally

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://localhost:5432/seo'
export SPRING_DATASOURCE_USERNAME='seo'
export SPRING_DATASOURCE_PASSWORD='…'
export FLYWAY_ENABLED=true
export JPA_DDL=none
mvn -f backend/pom.xml spring-boot:run
```

Leave `SPRING_DATASOURCE_URL` empty to stay on H2.

## Main tables

- `seo_audit` — summary columns + `report_json`
- `domain_metric_snapshot` — provider-attributed metrics
- `keyword_tracker` / `keyword_ranking` (+ `serp_features`)
- `openseo_domain_overview` / `openseo_backlink_metrics`
- `app_user`, `refresh_token`, `password_reset_token`, `email_verification_code`

No seed/`data.sql` scripts: empty schema after migrate.

## Manual apply (ops only)

Prefer letting the API run Flyway. For emergency/psql:

```bash
psql "$DATABASE_URL" -f database/migrations/V1__initial_schema.sql
# …only if you understand version ordering; prefer full Flyway migrate
```

## Ops checklist

- [ ] New change = new `V{n}__….sql` under **this** folder (never edit applied versions on shared DBs)
- [ ] `./scripts/check-migrations.sh` passes
- [ ] Backend tests pass (Flyway on H2)
- [ ] Compose: `POSTGRES_PASSWORD` set; backend health green after migrate
- [ ] Backup (`pg_dump` / managed snapshot) before production schema changes
