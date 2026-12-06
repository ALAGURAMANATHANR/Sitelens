# Package `client`

**Plain language:** Connectors to paid/external SEO and AI data services, plus short-term memory (cache).

## Responsibilities

| Client | Role | Required? |
| --- | --- | --- |
| `SerpApiClient` | Measured Google organic ranks (primary) | For rank checker |
| `DataForSeoClient` | Rank failover + measured domain metrics | Optional / failover |
| `OpenAiClient` | **Estimated** domain metrics only | Optional |
| `PageSpeedClient` | Runtime metrics on audits | Optional |
| `SeoProviderRouter` | Chooses provider per operation | Always on |
| `SerpProviderFailover` | Retries / circuit between SERP providers | With ranks |
| `TtlCache` | In-memory TTL cache | Always on |

**Rule:** OpenAI is never used for keyword rankings.

## Config

Env vars: `SERP_API_KEY`, `DATAFORSEO_*`, `OPENAI_*`, `PAGESPEED_API_KEY`, `SERP_PROVIDER_*`. Cache TTLs under `app.cache.*` in `application.yml`.
