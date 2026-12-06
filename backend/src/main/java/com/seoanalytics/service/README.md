# Package `service`

**Plain language:** The “brain” — orchestrates audits, rankings, auth, and provider calls.

## Responsibilities

Transactional business logic between controllers and repositories/clients.

## Key services

- `AuditService` — fetch → analyze → score → persist
- `KeywordRankService` / `KeywordCheckJobService` / `KeywordCheckScheduler` (scheduler **optional**)
- `DomainRatingService`, `OpenSeoIntegrationService`
- `AuthService`, `EmailVerificationService`, `PasswordResetService`
- `AiVisibilityService`, `CompetitorBenchmarkService`, `SecurityReaIntegrationService`
- `ProviderStatusService`, `McpService`, `OverviewService`

Enable scheduler only with `KEYWORD_SCHEDULER_ENABLED=true` after SERP providers are configured.
