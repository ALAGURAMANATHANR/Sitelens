# Application security — SiteLens (~1,000 users)

Practical controls for this Spring Boot + React stack: JWT/OAuth sessions,
validation, secrets, rate limits, tests, and AI-code review. Map each checklist
item to code under `backend/` and `frontend/`.

---

## 1. JWT + OAuth session model

| Token | Lifetime | Storage | Use |
| --- | --- | --- | --- |
| Access JWT (HS256) | ~15 min | `Authorization: Bearer` (memory) | API calls |
| Refresh token | Days, rotated | `HttpOnly; Secure; SameSite=Strict` cookie, path `/api/auth` | New access tokens |
| Supabase Google JWT | Provider-defined | Bearer (optional path) | `/api/auth/me` via JWKS verify |

### Issue access token

```java
// JwtService.createAccessToken — claims: sub, email, iat, exp, jti
String access = jwtService.createAccessToken(user);
```

### Verify on every request

```java
// JwtAuthenticationFilter
String header = request.getHeader("Authorization");
if (header != null && header.startsWith("Bearer ")) {
    JwtService.Claims claims = jwtService.verify(header.substring(7));
    SecurityContextHolder.getContext().setAuthentication(
        new UsernamePasswordAuthenticationToken(
            new AuthPrincipal(claims.userId(), claims.email()), null, List.of()));
}
```

### Protect routes

```java
// SecurityConfig — pattern to expand when locking product APIs
.authorizeHttpRequests(auth -> auth
    .requestMatchers("/api/auth/login", "/api/auth/register", /* … */).permitAll()
    .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
    .requestMatchers("/api/health").permitAll()
    // When ready:
    // .requestMatchers("/api/audits/**", "/api/keywords/**").authenticated()
    .anyRequest().permitAll()) // tighten to .authenticated() for production lockdown
```

### OAuth (Google via Supabase)

1. Set `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `SUPABASE_JWKS_URL`, redirect URL.
2. `GET /api/auth/google` → Supabase authorize URL.
3. Client sends Supabase access token as Bearer; `SupabaseJwtVerifier` validates via JWKS.
4. If Supabase env vars are blank, decoder fails closed (email/password JWT still works).

### Refresh / logout

- `POST /api/auth/refresh` with cookie → rotate refresh family, new access JWT.
- `POST /api/auth/logout` → revoke family, clear cookie.
- Never put refresh tokens in `localStorage`.

---

## 2. Input validation (injection + XSS)

### Backend — Bean Validation on every body

```java
public record LoginRequest(
    @NotBlank @Email @Size(max = 254) String email,
    @NotBlank @Size(max = 128) String password) {}

@PostMapping("/login")
public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request, …)
```

### SSRF / URL injection — `UrlGuard`

```java
URI safe = urlGuard.validate(rawUrl); // http(s) only, no private IPs, no userinfo
```

Use before any server-side fetch (`PageFetcher`, audits, security scan).

### SQL injection

Use Spring Data JPA / parameterized queries only. Do not concatenate user input into SQL.

### XSS (frontend)

- React escapes text nodes by default — keep it that way.
- Do **not** add `dangerouslySetInnerHTML` for audit HTML snippets.
- Treat provider/page excerpts as untrusted in agent briefs (already noted in product copy).
- CSP via nginx (Compose) is a hardening step when deploying behind TLS.

### Output / logs

Never log passwords, JWTs, refresh cookies, or raw SMTP credentials.
`StartupLogger` already sanitizes datasource URLs.

---

## 3. Secrets: `.env` vs `.env.example`

| File | Git? | Contents |
| --- | --- | --- |
| `.env`, `backend/.env`, `.env.local` | **Never** | Real secrets |
| `.env.example`, `backend/.env.example`, `frontend/.env.example` | **Yes** | Names + empty/safe defaults |

Root [`.gitignore`](../.gitignore):

```gitignore
.env
.env.*
!.env.example
```

**Rules**

1. Copy examples locally; fill secrets in private files or a secret manager.
2. Frontend may only hold non-secret `VITE_*` (e.g. `VITE_API_BASE_URL=/api`).
3. Provider keys (`SERP_API_KEY`, `DATAFORSEO_*`, `OPENAI_API_KEY`, `APP_JWT_SECRET`) stay on the backend.
4. After any handoff, rotate every secret the previous owner knew.

Required examples live at:

- [`.env.example`](../.env.example) — Compose / shared
- [`backend/.env.example`](../backend/.env.example) — API
- [`frontend/.env.example`](../frontend/.env.example) — public Vite vars

---

## 4. Rate limiting

| Layer | Class | Scope |
| --- | --- | --- |
| Auth | `AuthRateLimitService` | Login / register / reset / verify (IP + account) |
| API | `RateLimitFilter` | Per-IP buckets on `/api/**` |
| Body size | `RequestSizeLimitFilter` | Caps JSON payload size |

On exceed → `429` + `RATE_LIMITED` (+ retry hint). Auth failures use a generic message (no user enumeration on login).

---

## 5. Automated checks / tests

Run before merge:

```bash
# Backend security-relevant suites
mvn -f backend/pom.xml -Dtest=AuthIntegrationTest,JwtServiceTest,AuthRateLimitServiceTest,WebFiltersTest test

# Frontend
cd frontend && npm ci && npm test && npm run typecheck

# Secret / hygiene smoke (repo script)
./scripts/security-check.sh
```

CI (`.github/workflows/ci.yml`) already runs backend tests + frontend typecheck/tests/build on every PR.

**Minimum tests to keep green**

- Login rate limit → 429  
- Invalid refresh → 401  
- JWT verify rejects bad signature / expired  
- `UrlGuard` rejects `http://127.0.0.1` / metadata hosts  
- Register validation rejects weak passwords  

---

## 6. Treat AI-generated code as untrusted

Before merging any AI-authored auth/security change:

1. Trace secret handling — no new hard-coded keys or project URLs.
2. Confirm cookie flags: `HttpOnly`, `Secure`, `SameSite=Strict`, path `/api/auth`.
3. Confirm validation + rate limits were not removed.
4. Run the suites above; do not skip failing auth tests.
5. Prefer this repo’s patterns over generic “JWT in localStorage” tutorials.

---

## 7. Step-by-step implementation checklist

### A. Foundations (largely in place — verify)

- [x] Short-lived access JWT + rotating refresh cookie
- [x] `JwtAuthenticationFilter` + `/api/auth/me` authenticated
- [x] `@Valid` on auth and product request DTOs
- [x] `UrlGuard` for outbound URL fetches
- [x] Auth + global rate limits + body size limit
- [x] `.gitignore` ignores `.env*` except `!.env.example`
- [ ] Confirm production uses HTTPS so `Secure` cookies work
- [ ] Set `APP_JWT_SECRET` (≥32 Base64-decoded bytes) in prod

### B. Secrets hygiene (do now)

- [x] Ship `.env.example` / `backend/.env.example` with empty secrets
- [x] Remove hard-coded Supabase project URL defaults from `application.yml`
- [ ] Run `./scripts/security-check.sh` in CI or pre-push
- [ ] Rotate any secret that ever appeared in chat, logs, or git history

### C. Session lockdown (next product step)

- [ ] Change `SecurityConfig` so product routes require authentication (keep `/api/health` public)
- [ ] Wire frontend: in-memory access token, `credentials: 'include'`, 401 → refresh → retry
- [ ] Replace soft `AuthGatekeeper` localStorage unlock with real login/register UI
- [ ] Integration tests: product route → 401 without Bearer

### D. Ongoing

- [ ] Keep auth/rate-limit/UrlGuard tests in CI
- [ ] Review dependency advisories (`npm audit`, Maven OWASP optional)
- [ ] Review AI PRs with the untrusted-code checklist above

---

## Related code map

| Concern | Location |
| --- | --- |
| Issue/verify JWT | `auth/JwtService.java` |
| Bearer filter | `auth/JwtAuthenticationFilter.java` |
| Refresh cookies | `controller/AuthController.java` |
| Google OAuth start | `service/SupabaseGoogleOAuthService.java` |
| Route rules | `config/SecurityConfig.java` |
| Auth throttles | `auth/AuthRateLimitService.java` |
| API throttles | `web/RateLimitFilter.java` |
| SSRF guard | `seo/UrlGuard.java` |
| Password policy | `auth/StrongPasswordPolicy.java` |

API contract: [`docs/API.md`](./API.md).
