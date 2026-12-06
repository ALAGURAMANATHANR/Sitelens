# Package `web`

**Plain language:** Traffic rules that apply to almost every API call.

## Files

- `RateLimitFilter` — per-IP API rate limits
- `RequestSizeLimitFilter` — max body bytes
- `FilterResponses` — shared 429/413 JSON helpers

Configured via `app.rate-limit.*` in `application.yml`.
