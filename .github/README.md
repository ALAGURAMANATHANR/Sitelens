# CI

GitHub Actions workflow [`workflows/ci.yml`](./workflows/ci.yml) runs on pushes/PRs:

1. Backend: `mvn test package` (Java 21)
2. Frontend: `npm ci`, typecheck, Vitest, production build

No production provider secrets are required for CI. See [`docs/code-details.md`](../docs/code-details.md) for runtime env vars.
