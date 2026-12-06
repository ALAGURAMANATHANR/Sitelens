# Package `controller`

**Plain language:** The front door of the API — each file maps URLs to actions.

## Responsibilities

Thin HTTP adapters: `@Valid` bodies, status codes, cookies (auth). Business work is delegated to `service`.

## Notable controllers

| Controller | Path prefix | Notes |
| --- | --- | --- |
| `AuthController` | `/api/auth` | Register, login, refresh, … |
| `AuditsController` | `/api/audits` | Core on-page audits |
| `KeywordsController` | `/api/keyword-rank`, jobs | Measured ranks |
| `DomainRatingController` | `/api/domain-rating` | Authority metrics |
| `HealthController` | `/api/health` | Liveness / DB |
| `ProvidersController` | `/api/providers` | Config status for UI |
| Others | AI visibility, competitors, security, MCP, overview, OpenSEO | See `docs/API.md` |
