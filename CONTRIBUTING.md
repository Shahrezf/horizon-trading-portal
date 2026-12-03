# Contributing

## Branches

- `main` is protected and always deployable. No direct pushes.
- Branch from the latest `main`, named for the requirement:
  `feature/FR-06-trade-engine`, `fix/FR-05-stale-badge`, `docs/test-report`, `chore/ci-cache`.
- Rebase on `main` before opening a PR. PRs are **squash-merged**.

## Commits

Small, focused commits, pushed at least once per working session (never more than
a day of unpushed work). Use [Conventional Commits](https://www.conventionalcommits.org)
with the requirement ID:

```
feat(trade): reject duplicate idempotency key (FR-06)
fix(auth): revoke session on refresh-token reuse (NFR-03)
docs(readme): add Unit and Alpaca sandbox setup steps
```

A `TODO` must include a name and requirement ID: `// TODO(dmytro, FR-05): ...`

## Pull requests

- Fill in the PR template (requirement IDs, test case IDs, screenshots for UI).
- One approval from someone other than the author. Target turnaround: 24 hours.
- **Auth, trade engine and database migrations need two approvals**, including
  Dev (architecture/security) and Dmytro (backend/data). If Dmytro is the author,
  the second approver is Shahrez or Hersh.
- Who reviews what: Shahrez's frontend PRs → Dmytro (API use). Dev's and
  Dmytro's backend PRs → each other. Hersh's docs PRs → anyone.
- Before merge: CI green, all comments resolved, branch up to date with `main`.

## Required CI checks

| Check         | Runs                                                                          |
| ------------- | ----------------------------------------------------------------------------- |
| `frontend`    | ESLint, Prettier, `tsc`, API types vs `docs/openapi.yaml`, build, `npm audit` |
| `backend`     | Spotless (Google Java Format), unit + Testcontainers tests                    |
| `ai-service`  | Ruff lint/format, pytest, `pip-audit`                                         |
| `secret-scan` | gitleaks over the full history                                                |

OWASP Dependency-Check runs weekly (Dependency security workflow). Dependabot
opens weekly update PRs; review them like any other change.

## Code conventions

- Java: PascalCase classes, camelCase members, UPPER_SNAKE_CASE constants. Feature
  packages split into `controller` / `service` / `repository` / `dto`.
- React: PascalCase components in kebab-case files (`order-review-modal.tsx`).
- DB: snake_case tables and columns matching the ERD.
- REST: lowercase plural nouns under `/api/v1/` (`POST /api/v1/trades`).
- Comments explain _why_. Public service methods and shared components get
  Javadoc / TSDoc (inputs, outputs, errors). No commented-out code.
- Money and quantities: `BigDecimal` / `NUMERIC`. Never floating point.
- Every endpoint change updates `docs/openapi.yaml` in the same PR, then
  `npm run gen:api` in `frontend/`.

## Security rules

- The server is the authority: Bean Validation on every request DTO; client-side
  checks are only for quick feedback.
- User identity comes from the session, never the request body. Trade prices come
  from the backend market service, never the client.
- No `dangerouslySetInnerHTML` (ESLint blocks it).
- Secrets: only `.env.example` (placeholders) is committed. Real values live in
  Render / Vercel settings and GitHub Actions secrets. The gitleaks pre-commit hook
  and CI scan catch mistakes.
- **If a secret is ever committed:** treat it as leaked. Rotate it immediately,
  tell the team, then clean the history.
