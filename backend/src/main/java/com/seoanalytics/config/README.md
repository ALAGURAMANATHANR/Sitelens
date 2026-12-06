# Package `config`

**Plain language:** Switches and wiring — security rules, property binding, startup logs.

## Key files

- `SecurityConfig` — public vs authenticated routes, CORS, JWT filter, Supabase decoder
- `AppProperties` / `AuthProperties` — typed config from env / YAML
- `PasswordEncoderConfig`, `AsyncConfig`, `WebConfig`, `StartupLogger`

**Current:** SEO routes mostly `permitAll`. **Roadmap:** authenticate product APIs.
