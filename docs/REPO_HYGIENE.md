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

## Database migrations

**Canonical path:** `database/migrations/` (`V1`–`V6` today). Maven packages these
onto `classpath:db/migration` — do **not** commit duplicate `V*.sql` under
`backend/src/main/resources/db/migration/`.

Verify with `./scripts/check-migrations.sh`.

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
./scripts/check-migrations.sh
git branch -r           # expect origin/main (plus HEAD); no stale cursor/*
```
