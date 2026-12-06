# `src/services`

**Plain language:** How the UI talks to the backend.

## `api/`

- `client.ts` — typed `fetch`, timeout, base URL from `VITE_API_BASE_URL` (default `/api`)
- `endpoints.ts` — function per API operation
- `errors.ts` — normalize `{ error: … }` contract
- `keywordJobs.ts` — poll async rank jobs

**Never** put provider API keys in frontend env vars.
