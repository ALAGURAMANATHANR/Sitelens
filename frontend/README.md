# SiteLens — Frontend

**Analyze • Optimize • Rank** — React + TypeScript + Vite + Tailwind single-page app
for the SiteLens SEO workspace. All data is fetched from the backend API described in
[`../docs/API.md`](../docs/API.md); the UI never fabricates metrics.

## Requirements

- Node 24+ and npm 11+
- A running backend on `http://localhost:8081` (see the backend project)

## Setup

```bash
npm install
cp .env.example .env      # optional — defaults to /api
npm run dev               # http://127.0.0.1:5173
```

The only supported frontend environment variable is `VITE_API_BASE_URL`. The default,
`/api`, keeps requests same-origin: the Vite dev/preview proxy and the production nginx
config forward `/api` to the Spring backend on port 8081, so normal development does not
depend on browser CORS. Provider credentials (SerpApi, DataForSEO, OpenAI/OpenRouter,
PageSpeed Insights) belong on the **backend** and must never be added to frontend
environment variables.

## Scripts

| Command | Purpose |
| --- | --- |
| `npm run dev` | Start the Vite dev server on port 5173 |
| `npm run build` | Typecheck (`tsc --noEmit`) and produce a production build |
| `npm run preview` | Preview the production build |
| `npm run test` | Run the Vitest suite |
| `npm run typecheck` | Typecheck only |

## Structure

- `src/app/` — providers, routes and app composition
- `src/pages/` — landing, dashboard, audits, backlinks, performance, rank checker, reports, settings
- `src/components/` — layout, UI primitives, charts and shared cards
- `src/services/api/` — typed fetch wrapper, endpoint contracts and job polling
- `src/state/` — async data loading and refresh hooks
- `src/utils/` — formatting, validation, CSV and provider helpers
- `src/styles/` — design tokens and global styles

## Theming

Design tokens live in `src/styles/tokens.css` as CSS custom properties for the light
(`:root`) and dark (`.dark`) themes. The clean light monochrome theme is the default first
paint; Dark and System remain available from the theme menu. `tailwind.config.ts` maps
the tokens to utilities (`bg-background`, `text-foreground`, `border-border`,
`bg-primary`, `text-success`, …) so components do not hardcode brand colors. The theme
preference (`light` / `dark` / `system`) is persisted at `localStorage['sitelens.theme']`
and applied by an inline anti-FOUC script in `index.html` before React mounts.

## Tests

`npx vitest run` covers error parsing, CSV escaping, theme switching/persistence,
URL validation, route metadata, the audit scope note and chart empty states.

## Deeper documentation

- Master architecture & data flows: [`../docs/code-details.md`](../docs/code-details.md)
- Layer READMEs: `src/app`, `src/components`, `src/services`, `src/pages` (and each feature folder)
- HTTP contract: [`../docs/API.md`](../docs/API.md)
