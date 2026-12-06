# `src/app` — application shell wiring

**Plain language:** Starts the React app: routing, theme, and the free-use gate.

## Key files

- `App.tsx` — `/` → `LandingPage`; other paths → `AppShell` + `AppRoutes`
- `routes.tsx` — workspace routes, nav metadata, catch-all `NotFoundPage`
- `providers/` — `ThemeProvider`, `AuthGatekeeperProvider`

## Auth note (current)

`AuthGatekeeper` limits interactive analyses in the browser (`localStorage`). It is **not** account authentication. See `docs/code-details.md` roadmap.
