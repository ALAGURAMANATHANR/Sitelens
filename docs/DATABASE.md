# Database design & deploy — SiteLens (~1,000 users)

Practical guide for structuring, migrating, and deploying the app database.
**Recommendation for this stack:** PostgreSQL (Supabase or Docker) in shared
environments; keep Flyway as the only schema source of truth. H2 (Postgres mode)
is fine for local/tests only — not a production substitute for SQLite or Postgres.

---

## 1. Pick an engine (at this scale)

| | SQLite (+ WAL) | PostgreSQL | MongoDB |
| --- | --- | --- | --- |
| **Best for** | Single-node tools, demos, edge boxes | Multi-user web APIs (this app) | Document-heavy, flexible shapes |
| **Concurrency** | WAL helps readers; **one writer** at a time | Many concurrent writers + readers | Concurrent; no SQL transactions across docs the same way |
| **Schema** | Relational; migrations DIY or Flyway-like | Relational; strong constraints/FKs | Collections/documents; app-enforced rules |
| **Ops** | File backup/copy; no network DB | Managed (Supabase/RDS) or Docker volume | Atlas or self-host; indexes critical |
| **SiteLens fit** | Poor (Spring + Flyway + auth FKs assume SQL server) | **Primary choice** | Poor fit (JPA entities, SQL migrations already exist) |

**Rule of thumb for ~1k users**

- Choose **PostgreSQL** if more than one process/host writes, you need auth FKs,
  or you already run Spring Data JPA + Flyway (this repo).
- Choose **SQLite + WAL** only for a single app process on one machine with light
  write load (e.g. local CLI). Enable WAL: `PRAGMA journal_mode=WAL;`.
- Choose **MongoDB** only if your core model is nested documents without relational
  joins — not the case for SiteLens audits, rankings, and `app_user` / refresh tokens.

---

## 2. How to structure the schema

### Relational layout (PostgreSQL — use this)

Group tables by domain; keep auth separate from product data.

```
Auth
  app_user
  refresh_token          → FK app_user
  password_reset_token   → FK app_user
  email_verification_*   → FK app_user

Product
  seo_audit              (summary columns + report_json)
  domain_metric_snapshot
  keyword_ranking        (+ serp_features)
  … other analytics tables
```

**Modeling rules**

1. **Normalize identities** — UUID PKs; unique normalized email; never store plaintext passwords.
2. **Index what you query** — e.g. `checked_at`, `url`, `user_id`, token hashes.
3. **Store large blobs intentionally** — keep `report_json` as text/JSONB with summary columns for list views.
4. **UTC everywhere** — `TIMESTAMP WITH TIME ZONE`; app `hibernate.jdbc.time_zone: UTC`.
5. **Constraints over hope** — `UNIQUE`, `CHECK`, `ON DELETE CASCADE` on token tables.
6. **No Hibernate auto-DDL in prod** — `JPA_DDL=none`; Flyway owns schema.

### If you were on SQLite

Same relational model, but: one writer; put the DB file on durable disk; turn on
WAL + busy timeout; avoid network filesystems (NFS) for the DB file.

### If you were on MongoDB

Model one document per aggregate (e.g. audit report), embed small child data,
reference users by id, and create indexes on `url`, `checkedAt`, `userId`. You would
reimplement what Flyway + JPA already give you — avoid unless starting greenfield.

---

## 3. Migrations (structure + workflow)

**Source of truth in this repo**

```
database/migrations/                 # CANONICAL — edit only here
  V1__initial_schema.sql
  V2__keyword_serp_features.sql
  V3__openseo_analytics.sql
  V4__authentication.sql
  V5__email_verification.sql
  V6__openseo_organic_domain_metrics.sql

backend/pom.xml                      # copies the above → classpath:db/migration
backend/src/main/resources/db/migration/README.md   # pointer only (no V*.sql)
```

**Rules**

| Do | Don’t |
| --- | --- |
| Add new `V{n}__description.sql` under `database/migrations/` only | Commit `V*.sql` under `backend/.../db/migration/` |
| Keep SQL portable (PostgreSQL 16 + H2 `MODE=PostgreSQL`) | Use `JSONB`, `::casts`, `gen_random_uuid()`, `ILIKE`, etc. |
| Run Flyway on app startup (`FLYWAY_ENABLED=true`) | Rely on `ddl-auto=update` / leftover `schema.sql` |
| Run `./scripts/check-migrations.sh` in CI | Hand-edit production tables without a versioned script |

**Local / CI path:** default `dev` profile uses embedded H2 (Postgres mode +
`NON_KEYWORDS=POSITION`) so the same SQL runs. **Shared/prod path:** PostgreSQL 16
+ Flyway (`docker-compose` / Supabase).

**Manual apply (optional):**

```bash
psql "$SPRING_DATASOURCE_URL" -f database/migrations/V2__keyword_serp_features.sql
# Prefer letting the backend Flyway runner apply the full chain instead.
```

---

## 4. Environment variables

### Required for PostgreSQL (compose / Supabase / prod)

| Variable | Purpose |
| --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://host:5432/db` |
| `SPRING_DATASOURCE_USERNAME` | DB user |
| `SPRING_DATASOURCE_PASSWORD` | DB password (secret) |
| `FLYWAY_ENABLED` | `true` in shared envs |
| `JPA_DDL` | `none` (default) |
| `POSTGRES_PASSWORD` | Only for `docker-compose` DB service |

### Docker Compose (already wired)

```bash
export POSTGRES_PASSWORD='choose-a-strong-local-password'
docker compose up --build
# backend gets:
#   SPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/seo
#   SPRING_DATASOURCE_USERNAME=seo
#   SPRING_DATASOURCE_PASSWORD=$POSTGRES_PASSWORD
```

### Supabase / hosted Postgres

```bash
export SPRING_DATASOURCE_URL='jdbc:postgresql://<host>:5432/postgres'
export SPRING_DATASOURCE_USERNAME='postgres'
export SPRING_DATASOURCE_PASSWORD='<supabase-db-password>'
export FLYWAY_ENABLED=true
```

Use the **database** password (pooler vs direct host per provider docs). Prefer
SSL in production (`?sslmode=require` when the provider expects it).

### Do not put in git

- Passwords, connection strings with credentials, dump files, local `*.mv.db` / SQLite files with real data.

---

## 5. Deploy readiness checklist

### Before first shared deploy

- [ ] Postgres 16 (or Supabase) reachable from the API only (not public to the browser)
- [ ] Strong unique `POSTGRES` / DB password in a secret store or env — not in the image
- [ ] Persistent volume (compose `seo-db-data`) or managed storage enabled
- [ ] `FLYWAY_ENABLED=true`, `JPA_DDL=none`
- [ ] App healthcheck passes after migrations apply
- [ ] Backup method chosen: managed snapshots, or `pg_dump` on a schedule

### Each schema change

1. Write `V{n}__….sql` under `database/migrations/` (Maven packages it onto the Flyway classpath).
2. Run `./scripts/check-migrations.sh` and backend tests / boot against empty DB and against DB at previous version.
3. Backup prod → deploy API → Flyway applies → smoke-check critical queries.
4. If migration fails, restore from backup; fix script; ship a new version — do not “patch live” without a recorded migration.

### Capacity (~1,000 users)

PostgreSQL on a small managed instance (or one Docker host with a volume) is enough.
Watch connection count (Spring pool defaults are fine), disk for `report_json`, and
slow queries on unindexed filters. Add read replicas only if metrics show need —
unlikely at this size.

### SQLite deploy note (if you ever used it)

Ship one DB file on local disk; enable WAL; back up by checkpointing then copying
the file; never put the DB on ephemeral container FS without a volume.

### MongoDB deploy note (if you ever used it)

Define indexes in code/migration scripts; enable auth + TLS; take Atlas backups;
avoid unbounded document growth for audit payloads.

---

## 6. SiteLens decision (summary)

| Environment | Engine | Schema tool |
| --- | --- | --- |
| Local / tests | H2 (PostgreSQL mode) or Docker Postgres | Flyway |
| Compose stack | PostgreSQL 16 | Flyway on backend start |
| Production | PostgreSQL (e.g. Supabase) | Flyway; `ddl-auto=none` |

Stay on **PostgreSQL**. Do not migrate this app to SQLite or MongoDB unless you
are willing to replace JPA entities, auth FKs, and the Flyway chain.

Related: [`docs/API.md`](./API.md) (API contract), [`database/README.md`](../database/README.md).
Auth DDL: `database/migrations/V4__authentication.sql` and `V5__email_verification.sql`.
