# Client handoff checklist — SiteLens web app

Actionable checklist for packaging this codebase for a client (sale or transfer).
Goal: they can clone, configure, run, and own the stack without your secrets or
machine-specific paths.

---

## 1. Target folder structure (what to deliver)

```
sitelens/                         # or client-chosen product name
├── README.md                     # Setup, config, run, deploy (primary entry)
├── LICENSE                       # Ownership / license terms agreed in the sale
├── CHANGELOG.md                  # Optional: notable versions
├── .gitignore                    # Secrets, build artifacts, OS junk ignored
├── .env.example                  # Compose / shared non-secret placeholders only
├── docker-compose.yml
├── .github/workflows/            # CI the client can keep
├── docs/
│   ├── API.md
│   ├── HANDOFF.md                # This checklist
│   └── …                         # Other ops docs (DB, auth, rank tracker)
├── database/migrations/          # Canonical Flyway SQL (PostgreSQL 16)
├── backend/
│   ├── .env.example              # All backend knobs; empty secrets
│   ├── pom.xml                   # Locked dependency declarations (Maven)
│   ├── Dockerfile
│   └── src/main/java/…           # Modular packages (see §4)
└── frontend/
    ├── .env.example              # Public build-time vars only
    ├── package.json
    ├── package-lock.json         # Commit the lockfile
    ├── Dockerfile
    └── src/…                     # Modular UI (see §4)
```

Do **not** deliver: real `.env`, credential dumps, production DB exports with PII,
personal IDE settings with tokens, or `node_modules/` / `backend/target/`.

---

## 2. Secrets: `.env` vs `.env.example`

| File | In git? | Contains |
| --- | --- | --- |
| `.env`, `.env.local`, `backend/.env` | **Never** | Real passwords, API keys, JWT secrets |
| `.env.example`, `backend/.env.example`, `frontend/.env.example` | **Yes** | Variable **names**, safe defaults, empty secret values |

### Rules

1. Every secret the app reads must appear as a **blank or placeholder** in `*.env.example`.
2. Copy examples locally: `cp backend/.env.example backend/.env` (or use shell exports / a secret manager).
3. Frontend may only expose non-secret build vars (`VITE_*`). Provider keys stay on the backend.
4. After sale/handoff, **rotate every secret** the previous owner knew (DB, JWT, SMTP, SerpApi, etc.).
5. Deliver live credentials out-of-band (password manager / secure note) — never in the repo zip.

### SiteLens examples already expected

- Root / Compose: `POSTGRES_PASSWORD`
- Backend: `SPRING_DATASOURCE_*`, `APP_JWT_SECRET`, `SMTP_*`, `SERP_API_KEY`, `DATAFORSEO_*`, `OPENAI_API_KEY`, …
- Frontend: `VITE_API_BASE_URL=/api`

---

## 3. `.gitignore` (minimum)

Ensure the root `.gitignore` covers:

```gitignore
# Secrets
.env
.env.*
!.env.example

# Dependencies & builds
node_modules/
dist/
backend/target/
coverage/

# Runtime / local DB files
data/
backend/data/
*.mv.db
*.trace.db
*.log

# OS / IDE
.DS_Store
Thumbs.db
.idea/
.vscode/
*.iml
```

**Handoff check:** `git status` must not show real `.env` files. Search the tree for
leaked keys before transfer:

```bash
# Review staged/committed secrets (adjust patterns as needed)
git grep -iE 'api[_-]?key|password|secret|BEGIN RSA' -- ':!.env.example' ':!docs/**' || true
```

---

## 4. Modular code organization

Keep layers obvious so the client can navigate and extend the product.

### Backend (`com.seoanalytics`)

| Package | Responsibility |
| --- | --- |
| `controller` | HTTP routes only |
| `service` | Business logic / transactions |
| `auth` | JWT, filters, password policy |
| `client` | External providers (SerpApi, DataForSEO, …) |
| `dto` | Request/response contracts |
| `entity` + `repository` | Persistence |
| `config` | Security, CORS, properties |
| `web` | Cross-cutting filters (rate/size limits) |
| `seo` | Domain analysis engine |

### Frontend (`frontend/src`)

| Area | Responsibility |
| --- | --- |
| `app/` | Providers, router |
| `pages/` | Route-level screens |
| `components/` | Shared UI by domain (`ui`, `layout`, …) |
| `services/api` | HTTP client + endpoints |
| `state` / `types` / `utils` / `styles` | Cross-cutting |

Avoid dumping new features into a single “utils” God file; add a package/folder that
matches an existing domain.

---

## 5. Dependency management

| Stack | Source of truth | Handoff action |
| --- | --- | --- |
| Frontend | `package.json` + **`package-lock.json`** | Commit lockfile; document `npm ci` |
| Backend | `pom.xml` (+ Maven wrapper if present) | Document `mvn -f backend/pom.xml test` / `spring-boot:run` |
| Containers | `Dockerfile`s + `docker-compose.yml` | Document `docker compose up --build` |

**Checklist**

- [ ] Lockfiles committed; no “works on my machine” floating versions for installs
- [ ] CI installs from lockfile (`npm ci`, Maven from `pom.xml`)
- [ ] README lists required runtimes (Node LTS, Java 21, Docker, Maven 3.9+)
- [ ] Optional provider deps documented as optional (empty key = feature degraded, not crash)
- [ ] No private npm/Maven packages the client cannot access (or include credentials process)

---

## 6. README the client should get

Structure the root `README.md` so a new owner can go top-to-bottom without Slack:

1. **What it is** — one paragraph + stack bullets  
2. **Repository layout** — tree of folders  
3. **Prerequisites** — Java, Node, Docker, accounts (Supabase, SerpApi, …)  
4. **Configuration** — point to `*.env.example`; table of required vs optional vars  
5. **Quick start** — backend, frontend, and Compose paths  
6. **Verification** — `GET /api/health`, open dashboard URL  
7. **Docs index** — links to API, DB, handoff, ops guides  
8. **Support / ownership** — who owns secrets after transfer; how to rotate  

Remove personal absolute paths (e.g. `C:\tools\…`) from the client-facing README or
mark them as “reference workstation only.”

---

## 7. Pre-transfer checklist (do in order)

### A. Clean the tree

- [ ] Confirm `.gitignore` ignores `.env*` except `!.env.example`
- [ ] Add/refresh `backend/.env.example` and `frontend/.env.example` (and root if Compose needs it)
- [ ] Strip real secrets from `application.yml` defaults where possible (prefer empty + env)
- [ ] Delete local `data/`, logs, and accidental dumps from the deliverable
- [ ] Run secret scan / review `git log` for committed credentials; rotate if found

### B. Prove it runs cold

- [ ] Fresh clone on a clean machine (or empty dir)
- [ ] `cp` examples → local env; fill secrets from the secure handoff note
- [ ] `mvn -f backend/pom.xml test` and `npm ci && npm test` (or CI green)
- [ ] `docker compose up --build` with `POSTGRES_PASSWORD` set
- [ ] Hit `/api/health` and load the UI

### C. Documentation pack

- [ ] README setup + config sections accurate
- [ ] `docs/API.md` current for endpoints the client paid for
- [ ] This handoff doc included
- [ ] License / assignment paperwork attached outside git if needed

### D. Access transfer

- [ ] Transfer or recreate cloud projects (Git host, Supabase, DNS, email SMTP)
- [ ] Rotate DB password, `APP_JWT_SECRET`, all provider API keys
- [ ] Remove seller SSH keys / deploy tokens / CI secrets; client adds their own
- [ ] Hand over admin contacts and renewal dates for paid APIs

### E. Post-handoff

- [ ] Seller loses write access once payment/terms clear (per contract)
- [ ] Client confirms they can deploy without seller credentials
- [ ] Optional: short recorded walkthrough of configure → run → deploy

---

## 8. One-page “day one” commands for the client

```bash
# Configure
cp backend/.env.example backend/.env          # fill secrets
cp frontend/.env.example frontend/.env.local  # usually VITE_API_BASE_URL=/api only

# Option A — containers
export POSTGRES_PASSWORD='client-chosen-strong-password'
docker compose up --build

# Option B — local processes
mvn -f backend/pom.xml spring-boot:run
cd frontend && npm ci && npm run dev
```

Dashboard (Compose): `http://localhost:8082` · API: `http://localhost:8081` · Dev UI: `http://localhost:5173`

---

## Related

- [`docs/API.md`](./API.md) — HTTP contract  
- Root [`README.md`](../README.md) — product overview and quick start  
- Root [`.gitignore`](../.gitignore) — ignore rules for secrets and builds  
