# Horizon: Crypto Trading Portal (INFO 4290, Team 6)

Practice-mode crypto trading portal. **No real money ever moves.** Every authenticated screen,
trade confirmation, receipt and AI response shows the practice-mode / not-financial-advice
disclaimer (NFR-08).

Requirements, test cases and tasks live in the team docs:
FR-01..FR-12, NFR-01..NFR-10, TC001..TC031, tasks T1..T22 (GitHub board). Reference them by ID
in branches, commits and PRs. Task status and the plan: `docs/Horizon_Demo_Roadmap.md`.

**Solo for now:** Shahrez builds every task. Ignore the board's `owner:*` labels; don't route work
or reviews to teammates. PRs are squash-merged once CI passes and Shahrez says so.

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
- `npm run dev`, `npm run lint`, `npx prettier --check .`, `npx tsc --noEmit`, `npm test` (Vitest),
  `npm run build`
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
- Frontend calls the backend ONLY through `frontend/src/lib/api/client.ts` (same-origin `/api/v1`)
- No `dangerouslySetInnerHTML` (ESLint bans it). No tokens in localStorage/sessionStorage
- Secrets: only `.env.example` is committed. Never read, print or commit `.env`
- Pin exact dependency versions. Check advisories before adding one. Never `npm audit fix --force`
- Major version upgrades (Spring Boot 4, ESLint 10, etc.) are out of scope for v1

## Backend conventions

- Package per feature under `com.group6.horizon`: `auth`, `bank`, `wallet`, `market`, `trade`,
  `portfolio`, `watchlist`, `audit`, `admin`, plus `config` and `common`. `demo` seeds the optional
  demo account (`docs/setup/demo-account.md`). `admin` is the FR-12 page (`docs/setup/admin.md`,
  `ADMIN_EMAILS`)
- Inside a feature: `XController`, `XService`, `XRepository`, `dto/` (records), entities
- `SecurityConfig` is deny-by-default and stateless. Add new public endpoints there explicitly
- CSRF: `CookieCsrfTokenRepository.withHttpOnlyFalse()`; XSRF cookie is the only JS-readable cookie
- Return errors as RFC 7807 `ProblemDetail`
- Security events (failed login, CSRF reject, refresh reuse, forbidden) go to `audit_log` (NFR-09)
- Unit and Alpaca are sandboxes only (`SandboxGuard` refuses other base URLs). Provider calls carry
  the request's Idempotency-Key and save each provider id before the next step, so retries resume

## Wallet and money design (T11, decided Dec 7) — do not change without asking

- Unit sandbox = the user's bank: $10,000 practice balance, caps deposits, the FR-02 link step
- The wallet is Horizon's own append-only ledger (`ledger_entries`, V5). Cash = SUM of a user's
  entries. Never UPDATE or DELETE an entry; correct with a new one
- A deposit debits Unit, then is credited to the ledger at once. The Alpaca ACH transfer behind it
  settles in the background (`BankingSettler`); a rejected transfer gets a reversal entry
- Trades (T13) fill against the ledger at live CoinGecko prices, not as Alpaca orders. Alpaca cash
  journals are not used: the sandbox only executes them up to ~$50
- A trade locks the user's row, then the holding row, in one transaction (`TradeService`). Keep
  that lock order in anything else that changes cash or holdings
- Conversions (F8, agreed Dec 7): `ConversionService` sells A and buys B at one price snapshot with a
  0.5% fee. It locks the user row, then both holdings in alphabetical order. The `conversions` row (V9)
  holds the Idempotency-Key, and its two trade legs have none. The ledger gets +X and −X, so cash
  doesn't change. B's average cost includes the fee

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

Live at https://horizon.shahrez.com: register → verify email → link sandbox bank → fund wallet
(instant) → buy/sell at live prices with order review and receipt → dashboard and Portfolio page
with holdings, P&L and 30-day value history. T1 to T16 and T18 (live end-to-end, #100, #101,
#103) are done, and so are feedback round 1 (F1 to F8), the watchlist (FR-09) and the admin page
(FR-12). **Now: T19** (test report `docs/testing/test-report.md`, all 43 cases run) is in review.
Then T20 security pass, T21 usability (with TC030), T17 FastAPI stub, T22 docs.
Locally set `MAIL_PROVIDER=smtp` so test sign-ups go to Mailpit, not Resend.
