# Package `seo`

**Plain language:** Downloads a public page safely and checks its HTML for SEO problems.

## Responsibilities

- `UrlGuard` — SSRF protection
- `PageFetcher` — HTTP get with limits / redirect checks
- `SeoAnalyzer` — static checks → `SeoFinding`s
- `SeoScoringService` — severity-weighted site health
- `RobotsPolicy` / `AiCrawlerAccessCatalog` — AI crawler robots evidence

## Inputs / outputs

- **In:** URL string  
- **Out:** findings, category scores, limitations text (e.g. no JS execution)
