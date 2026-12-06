# Authentication design — SiteLens (~1,000 users)

Practical JWT auth for this repo’s Spring Boot 3 + React stack. Backend
`/api/auth` is largely implemented; use this doc as the map, checklist, and
security baseline for finishing client wiring and locking down product APIs.

**Scale note:** At ~1,000 users, a single Spring Boot service with PostgreSQL,
short-lived access JWTs, and rotating refresh cookies is enough. You do not need
a dedicated identity microservice or Redis for rate limits yet (in-memory windows
are fine on one instance; move to Redis if you run multiple API replicas).

---

## 1. Backend folder structure

Keep auth concerns in dedicated packages. Controllers stay thin; crypto and
token rules live under `auth/`.

```
backend/src/main/java/com/seoanalytics/
├── controller/
│   └── AuthController.java          # HTTP: register, login, refresh, logout, me, resets
├── service/
│   ├── AuthService.java             # Register / authenticate / password change
│   ├── EmailVerificationService.java
│   ├── PasswordResetService.java
│   └── SupabaseGoogleOAuthService.java
├── auth/                            # Middleware-equivalent + token/crypto helpers
│   ├── JwtService.java              # Create + verify HS256 access tokens
│   ├── JwtAuthenticationFilter.java # Bearer → SecurityContext
│   ├── RefreshTokenService.java     # Issue / rotate / revoke refresh families
│   ├── AuthRateLimitService.java    # Per-IP + per-account auth throttles
│   ├── AuthPrincipal.java           # Authenticated user on the request
│   ├── StrongPasswordPolicy.java
│   ├── PasswordBreachChecker.java
│   └── SupabaseJwtVerifier.java     # Optional Google/Supabase JWT path
├── dto/auth/                        # Validated request/response records
│   ├── RegisterRequest.java
│   ├── LoginRequest.java
│   ├── TokenResponse.java
│   └── …
├── entity/auth/
│   ├── UserEntity.java
│   ├── RefreshTokenEntity.java
│   ├── EmailVerificationCodeEntity.java
│   └── PasswordResetTokenEntity.java
├── repository/auth/                 # Spring Data JPA repositories
├── config/
│   ├── SecurityConfig.java          # Filter chain, public vs protected routes
│   ├── AuthProperties.java          # JWT secret, TTLs, rate-limit knobs
│   └── PasswordEncoderConfig.java   # BCrypt (or Argon2) encoder bean
└── web/
    ├── RateLimitFilter.java         # Global API rate limit
    └── RequestSizeLimitFilter.java  # Payload size cap
```

**Mental model**

| Layer | Owns |
| --- | --- |
| `controller` | HTTP status codes, cookies, DTO binding |
| `service` | Business rules and transactions |
| `auth` | Tokens, filters, rate limits, password policy |
| `dto/auth` | Input validation (`@Email`, `@Size`, `@Pattern`) |
| `entity` / `repository` | Persistence only — never return password hashes |

---

## 2. Token model (what to issue)

| Token | Lifetime | Where it lives | Purpose |
| --- | --- | --- | --- |
| Access JWT | ~15 minutes | `Authorization: Bearer …` (memory on the client) | Authorize API calls |
| Refresh token | Days (rotated) | `HttpOnly; Secure; SameSite=Strict` cookie, path `/api/auth` | Mint new access tokens |

Access JWT claims (SiteLens): `sub` (user id), `email`, `iat`, `exp`, `jti`.

Do **not** put the refresh token in `localStorage`. Do **not** put long-lived
secrets in the JWT payload.

---

## 3. Flows (concise)

### Registration

1. Client `POST /api/auth/register` with `{ email, password }`.
2. Controller validates DTO → `AuthService.register`.
3. Rate-limit IP + email → enforce strong password → reject breached passwords.
4. Normalize email, hash password (`PasswordEncoder`), save unverified user.
5. Email a short verification code; return `201` + public user fields (no hash).

```http
POST /api/auth/register
Content-Type: application/json

{ "email": "alex@example.com", "password": "Correct-Horse-Battery-9!" }
```

```json
// 201
{ "id": "…", "email": "alex@example.com", "createdAt": "2026-12-06T14:00:00Z" }
```

Then: `POST /api/auth/verify-email` with `{ email, code }` before login.

### Login

1. Client `POST /api/auth/login`.
2. Rate-limit → constant-time style verify (dummy hash if user missing).
3. Require verified email.
4. Issue refresh session + access JWT.
5. Set refresh cookie; return access token in JSON.

```http
POST /api/auth/login
Content-Type: application/json

{ "email": "alex@example.com", "password": "Correct-Horse-Battery-9!" }
```

```json
// 200 + Set-Cookie: refresh_token=…; HttpOnly; Secure; SameSite=Strict; Path=/api/auth
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { "id": "…", "email": "alex@example.com", "createdAt": "…" }
}
```

### Authenticated request

```http
GET /api/auth/me
Authorization: Bearer <accessToken>
```

`JwtAuthenticationFilter` verifies the JWT, sets `AuthPrincipal` on the
`SecurityContext`. Controllers read it with `@AuthenticationPrincipal`.

### Refresh

```http
POST /api/auth/refresh
Cookie: refresh_token=…
```

Server rotates the refresh token (old one invalid) and returns a new access JWT.
Reuse of a revoked/rotated token should fail the whole family (already the intent
of `RefreshTokenService`).

### Logout

```http
POST /api/auth/logout
Cookie: refresh_token=…
```

Revoke family + clear cookie. Client drops the in-memory access token.

---

## 4. Minimal code shapes (copy patterns, not secrets)

### Validated register DTO

```java
public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(min = 12, max = 128)
        @Pattern(regexp = StrongPasswordPolicy.VALIDATION_REGEX,
                message = StrongPasswordPolicy.VALIDATION_MESSAGE)
        String password) {}
```

### Issue access token (concept)

```java
// header.payload.signature — HS256, short exp, sub = userId
String accessToken = jwtService.createAccessToken(user);
```

### Protect a route

```java
// SecurityConfig
.requestMatchers("/api/auth/login", "/api/auth/register", /* … */).permitAll()
.requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
.requestMatchers("/api/audits/**", "/api/keywords/**").authenticated() // when ready
```

### Frontend: attach bearer + credentials

```ts
// Keep accessToken in memory (module/React state). Refresh via cookie.
await fetch(`${base}/auth/me`, {
  headers: { Authorization: `Bearer ${accessToken}` },
  credentials: 'include',
});
```

---

## 5. Security essentials

### Input sanitization / validation

- Validate every auth body with Jakarta Bean Validation (`@Valid` on controllers).
- Normalize emails (`trim` + lower-case) before uniqueness checks.
- Cap string lengths (`email` ≤ 254, `password` ≤ 128) to stop abuse payloads.
- Never reflect raw passwords or tokens in logs or error bodies.
- Treat URL / HTML inputs elsewhere with existing `UrlGuard` / Jsoup rules — do not
  trust client-supplied HTML.

### Rate limiting

| Surface | Mechanism in this repo |
| --- | --- |
| Login / register / reset / verify | `AuthRateLimitService` (IP + hashed account key) |
| General `/api/**` | `RateLimitFilter` (per IP + route bucket) |
| Bodies | `RequestSizeLimitFilter` |

On `429`, return a stable error code and `Retry-After` / `retryAfterSeconds`.
Do not reveal whether an email exists on password-reset request (generic 202).

### Passwords

- Hash with a slow KDF (`PasswordEncoder` — BCrypt/Argon2); never store plaintext.
- Enforce length + complexity (`StrongPasswordPolicy`).
- Optionally reject known-breached passwords (`PasswordBreachChecker`).
- On password change, revoke all refresh tokens for that user.

### Tokens & cookies

- `APP_JWT_SECRET`: Base64, ≥ 32 decoded bytes; required in `prod`.
- Access tokens short-lived; refresh HttpOnly + Secure + SameSite=Strict.
- Cookie path limited to `/api/auth`.
- Constant generic failure message on bad login (`Email or password is incorrect.`).

### Treat AI-generated code as untrusted

Assume any AI-authored auth snippet can be wrong or unsafe until you prove otherwise:

1. **Review before merge** — check secret handling, cookie flags, and error messages.
2. **Run existing tests** — `AuthIntegrationTest`, `JwtServiceTest`,
   `AuthRateLimitServiceTest`, `AuthServiceTest`.
3. **Never paste production secrets** into prompts or commit them.
4. **Prefer this repo’s patterns** over generic “JWT tutorial” code (different
   stacks invent insecure defaults: long-lived JWTs in `localStorage`, no rotation).
5. **Threat-check diffs** — does the change weaken rate limits, skip validation,
   log tokens, or open a previously protected route?

---

## 6. Step-by-step checklist

### A. Foundations (done in backend — verify, don’t reinvent)

- [x] User + refresh + verification + reset tables (Flyway / `database/migrations`)
- [x] `AuthController` + `AuthService` + `JwtService` + refresh rotation
- [x] `SecurityConfig` with public auth endpoints and JWT filter
- [x] Auth-specific and global rate limits + request size limits
- [x] Strong password policy + optional breach check hook
- [ ] Set production secrets: `APP_JWT_SECRET`, SMTP_*, Supabase Google vars if used
- [ ] Confirm HTTPS termination so `Secure` cookies work in prod

### B. Lock down product APIs (remaining)

- [ ] Decide which SEO routes require login (recommended: all mutating + costly
      provider calls; keep `/api/health` public)
- [ ] Change `SecurityConfig` from `.anyRequest().permitAll()` to authenticated
      defaults with an explicit public allow-list
- [ ] Add integration tests that `401` without a bearer token

### C. Frontend session (remaining)

- [ ] Replace soft `AuthGatekeeper` local unlock with real register / verify / login UI
- [ ] Store access token in memory only; call `/api/auth/refresh` with `credentials: 'include'`
- [ ] Extend `services/api/client.ts` to send `Authorization` and handle `401` → refresh → retry once
- [ ] Wire logout to `POST /api/auth/logout` and clear client state
- [ ] Add login/register Vitest coverage for happy path + 401/429

### D. Ops for ~1,000 users

- [ ] Monitor `429` and auth failure rates
- [ ] Plan Redis-backed rate limits only if you scale to multiple API instances
- [ ] Rotate `APP_JWT_SECRET` via a documented procedure (brief dual-key window if needed)
- [ ] Keep email verification + password reset SMTP monitored (bounce/spam)

---

## 7. Endpoint map

| Method | Path | Auth |
| --- | --- | --- |
| `POST` | `/api/auth/register` | Public |
| `POST` | `/api/auth/verify-email` | Public |
| `POST` | `/api/auth/verify-email/resend` | Public |
| `GET` | `/api/auth/google` | Public (redirect) |
| `POST` | `/api/auth/login` | Public |
| `POST` | `/api/auth/refresh` | Refresh cookie |
| `POST` | `/api/auth/logout` | Refresh cookie |
| `GET` | `/api/auth/me` | Bearer access token |
| `POST` | `/api/auth/password-reset/request` | Public |
| `POST` | `/api/auth/password-reset/confirm` | Public |

Authoritative contract details: [`docs/API.md`](./API.md).

---

## 8. Current gap summary

| Area | Status |
| --- | --- |
| Backend email/password JWT + refresh | Implemented |
| Auth rate limits + validation | Implemented |
| Google via Supabase JWT | Implemented (optional path) |
| Product API authentication | Still mostly public (`permitAll`) |
| Frontend real session | Soft gate only (`AuthGatekeeper` localStorage) |

Implement **B** then **C** next; do not rebuild the backend auth package from scratch.
