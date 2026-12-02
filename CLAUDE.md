# Horizon: Crypto Trading Portal (INFO 4290, Team 6)

Practice-mode crypto trading portal. **No real money ever moves.** Every authenticated screen,
trade confirmation, receipt and AI response shows the practice-mode / not-financial-advice
disclaimer (NFR-08).

Requirements, test cases and tasks live in the team docs:
FR-01..FR-12, NFR-01..NFR-10, TC001..TC031, tasks T1..T22 (GitHub board). Reference them by ID
in branches, commits and PRs.

## Layout

```
frontend/        Next.js 16 (App Router, TypeScript, Tailwind 4). /api/* rewritten to the backend
backend/         Spring Boot 3.5, Java 21, Maven wrapper. Single gateway to DB and external APIs
ai-service/      FastAPI. v1 contract stub only (advisor is v2)
db/migrations/   Flyway SQL. The ONLY way the schema changes
docs/            openapi.yaml (source of truth for the API), contracts/, decisions/, setup/
infra/           WireMock stubs for CoinGecko (local only)
```

## Commands (Windows dev machine; use Git Bash syntax)

Local stack:
- `docker compose up --build -d` then `docker compose logs -f backend`
- `docker compose down` (add `-v` only when you intend to wipe the local DB)
- Health: http://localhost:8080/api/v1/health, http://localhost:8000/health, http://localhost:3000

Backend (`cd backend`):
- `./mvnw spotless:apply` before committing Java
- `./mvnw verify` runs unit + Testcontainers tests (Docker must be running)
- `./mvnw test -Dtest=ClassName` for one test class

Frontend (`cd frontend`):
- `npm run dev`, `npm run lint`, `npx prettier --check .`, `npx tsc --noEmit`, `npm run build`
- `npm run gen:api` after ANY change to `docs/openapi.yaml`. CI fails if types are stale

AI service (`cd ai-service`): `ruff check .`, `ruff format --check .`, `pytest`

**Definition of done for any change:** the CI checks for the touched area pass locally
(the lists above). Do not report a task done without running them.

## Rules

- Never commit to `main`. Branch per task: `feature/T7-auth-backend`, `fix/...`, `docs/...`
- Conventional Commits with requirement ID: `feat(auth): rotate refresh token on use (FR-01, NFR-03)`
- Endpoint change → update `docs/openapi.yaml` in the same commit → `npm run gen:api`
- Schema change → new `V{n}__description.sql`. Never edit a migration that is on `main`
- Money and quantities: `BigDecimal` in Java, `NUMERIC` in SQL. Never float/double
- User identity always comes from the session, never from the request body or path
- Frontend calls the backend ONLY through `frontend/lib/api/client.ts` (same-origin `/api/v1`)
- No `dangerouslySetInnerHTML` (ESLint bans it). No tokens in localStorage/sessionStorage
- Secrets: only `.env.example` is committed. Never read, print or commit `.env`
- Pin exact dependency versions. Check advisories before adding one. Never `npm audit fix --force`
- Major version upgrades (Spring Boot 4, ESLint 10, etc.) are out of scope for v1

## Backend conventions

- Package per feature under `com.group6.horizon`: `auth`, `bank`, `wallet`, `market`, `trade`,
  `portfolio`, `audit`, plus `config` and `common`
- Inside a feature: `XController`, `XService`, `XRepository`, `dto/` (records), entities
- `SecurityConfig` is deny-by-default and stateless. Add new public endpoints there explicitly
- CSRF: `CookieCsrfTokenRepository.withHttpOnlyFalse()`; XSRF cookie is the only JS-readable cookie
- Return errors as RFC 7807 `ProblemDetail`
- Security events (failed login, CSRF reject, refresh reuse, forbidden) go to `audit_log` (NFR-09)

## Auth design (FR-01, NFR-01..03) — do not change without asking

- Passwords: BCrypt (Spring `PasswordEncoder`)
- Access token: signed JWT (HS256, key from `JWT_SIGNING_KEY`), 15 min, cookie `hz_access`,
  HttpOnly, SameSite=Lax, Path=/, Secure controlled by `app.security.secure-cookies` (`SECURE_COOKIES`) (false locally)
- Refresh token: opaque random 32 bytes, stored only as SHA-256 hash in `refresh_sessions` with a
  `family_id`. 7 days. Cookie `hz_refresh`, HttpOnly, Path=/api/v1/auth
- Rotation: every `/auth/refresh` marks the old row used and issues a new one in the same family
- Reuse detection: a used or revoked refresh token → revoke the whole family, audit, 401 (TC005)
- Logout: revoke the family, clear both cookies (TC006)
- Frontend never sees a token. Session state comes from `GET /api/v1/auth/me`

## Frontend conventions

- Route groups: `(auth)` login/register, `(onboarding)`, `(app)` behind the guard with `AppShell`
- UI components from shadcn/ui in `components/ui/`. Feature components next to their route
- On 401, `client.ts` tries `POST /auth/refresh` once, retries, then redirects to `/login`
- Mock data must be visibly labelled "Sample data" until the real endpoint exists

## Current focus

Local demo: register → login → dashboard with disclaimer → refresh stays logged in → logout →
dashboard redirects to login. Tasks T3, T4 (auth part), T5, T7, T8 are done. Now: T6 deployment to https://horizon.shahrez.com
(Vercel + Render + Neon, see `docs/setup/deployment.md`), then T11 Unit + Alpaca.
