# Repository hygiene — SiteLens

Canonical state of what belongs on `main` and what must stay out of git.

## Canonical branch

**GitHub keeps `main` only.** Feature / agent branches (`cursor/*`) from closed
work are deleted after merge. Do not leave long-lived PR branches on the remote
once their content is on `main`.

## Removed (must not be committed)

| Item | Why |
| --- | --- |
| `backend/target/` | Maven build output |
| `backend/data/` (and `data/`) | Embedded H2 runtime DB for local `dev` |
| `node_modules/`, `dist/`, `coverage/` | Install / build artifacts |
| Real `.env` files | Secrets |
| Stale `cursor/*` branches | Closed PR leftovers |

## Fixed

`database/migrations/` must mirror Flyway under
`backend/src/main/resources/db/migration/` (**V1–V6** today):

- `V1__initial_schema.sql`
- `V2__keyword_serp_features.sql`
- `V3__openseo_analytics.sql`
- `V4__authentication.sql`
- `V5__email_verification.sql`
- `V6__openseo_organic_domain_metrics.sql`

When you add a new Flyway version in the backend, copy it into
`database/migrations/` in the same commit.

## Kept on `main`

- All application source (backend + frontend)
- Docs under `docs/` (including this file)
- Safe templates: `.env.example`, `backend/.env.example`, `frontend/.env.example`
- CI (`.github/workflows/`), Docker Compose, Dockerfiles
- `scripts/security-check.sh`

## Quick checks before push

```bash
./scripts/security-check.sh
git status -sb          # expect a clean tree; no .env / target / data
ls database/migrations  # expect V1…Vn matching Flyway
git branch -r           # expect origin/main (plus HEAD); no stale cursor/*
```
