# Package `auth`

**Plain language:** Login security — passwords, tokens, and abuse limits for accounts.

## Responsibilities

- Issue/verify HS256 access JWTs (`JwtService`)
- Bearer filter (`JwtAuthenticationFilter`)
- Refresh token families (`RefreshTokenService`)
- Password policy + optional breach check
- Auth rate limits (`AuthRateLimitService`)
- Optional Supabase JWT verify for Google

## Key files

`JwtService`, `JwtAuthenticationFilter`, `RefreshTokenService`, `StrongPasswordPolicy`, `AuthRateLimitService`, `SupabaseJwtVerifier`

## Current vs roadmap

**Current:** Auth API works; product SEO routes remain publicly callable.  
**Planned:** Enforce JWT on product APIs; wire real frontend sessions.
