# Auth pages

Login, register, and email verification for SiteLens.

Access JWT is kept in memory; refresh uses the HttpOnly cookie via `credentials: 'include'`.
Product routes are wrapped with `RequireAuth` after the backend JWT lockdown.
