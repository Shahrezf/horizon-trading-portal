# Horizon: Auth Demo Roadmap (Oct 27 to 28, 2026)

**Goal:** a locally hosted shell of Horizon that demos the full auth loop.
**Owner:** Shahrez is taking all tasks for this sprint.
**Deferred:** T6 deployment (Vercel / Render / Neon) moves to phase 2 or 3.
**Status (end of Oct 27):** Steps 0 to 6 are built and merged into the integration branch
`demo/auth-loop`. Step 7 (clean rebuild, rehearsal, screenshots) is still to do. Development is
paused here while the midterm report and presentation are written. See [Progress log](#progress-log-oct-27).

## Demo script (what must work)

| # | Step | Proves | Test case |
|---|---|---|---|
| 1 | Register a new account (show the "Password is required." error first) | Validation, BCrypt, account creation | TC001, FR-01 |
| 2 | Log in | Secure HttpOnly cookies set, redirect to dashboard | TC002, NFR-01 |
| 3 | Land on the dashboard with the disclaimer banner | App shell, NFR-08 | TC022 |
| 4 | Refresh the page, still logged in | Session survives reload; refresh token rotation | NFR-03 |
| 5 | Log out | Refresh session revoked, cookies cleared | TC006 |
| 6 | Open /dashboard directly, get sent to /login | Route guard, 401 handling | TC003 |
| 7 | Show the GitHub Actions run, all green, incl. auth tests | CSRF, reuse detection, logout revocation tests | TC004, TC005, TC006 |

Bonus to show in DevTools: Application → Cookies shows `hz_access` and `hz_refresh` as HttpOnly, and no tokens in localStorage.

## Tasks this sprint touches

| Task | Phase | Scope for the demo | Planned status | Actual status (Oct 27) |
|---|---|---|---|---|
| T1 Repo, CI | 1 | Add CLAUDE.md and .claude/settings.json | Done (branch protection still pending Pro) | Done. CLAUDE.md fix in PR #55. Branch protection still pending Pro |
| T2 Docker Compose | 1 | No change | Done | Done, plus a one-click launcher: `scripts/start-local.ps1` and `Start Horizon.exe` (`chore/T2-local-launcher`, no PR yet) |
| T3 Migrations | 1 | `V2__core_schema.sql`: `users`, `refresh_sessions`, `audit_log` (required). `linked_accounts`, `portfolios`, `holdings`, `trades`, `price_snapshots` if time allows | Partial or Done | Partial: the three required tables only (PR #52). The optional v1 tables were cut |
| T4 OpenAPI | 1 | Check the auth endpoints and schemas exist and match the design below; patch if not; `npm run gen:api` | Done | Done (PR #53) |
| T5 Frontend scaffold | 1 | Add shadcn/ui (button, input, label, card, form, sonner, dropdown-menu, avatar, badge) | Done | Done (PR #56) |
| T6 Deployment | 1 | Deferred | Not started | Not started (deferred) |
| T7 Auth backend | 2 | Register, login, logout, refresh, me; BCrypt; JWT cookie; rotation; reuse detection; tests | Done | Done. 23 backend tests green in CI (PR #54, stacked on T3) |
| T8 Auth UI | 2 | Login and register pages, guard on `(app)`, logout, refresh-then-retry in `client.ts` | Done | Done. In `demo/auth-loop`; PR waits for #53 and #56 to merge |
| T16 Audit logging | 3 | Auth slice only: login failure, CSRF reject, refresh reuse, logout | Partial | Partial as planned: `LOGIN_FAILED`, `CSRF_REJECTED`, `REFRESH_REUSE`, `LOGOUT`. Other 403s are not audited yet |
| T15 Portfolio dashboard (UI) | 3 | Dashboard layout only, cards show labelled sample data | Partial (UI shell) | Partial (UI shell) as planned. In `demo/auth-loop`; PR waits for T8 |
| T20 Security test pass | 4 | Auth tests only (TC003 to TC006) | Partial | Partial as planned: TC001 to TC006 covered by `AuthIntegrationTest` and `SecurityBaselineTest` |
| T22 Documentation | 1 to 4 | README run steps, OpenAPI updated | Ongoing | Ongoing: OpenAPI updated (T4), this roadmap updated. README not yet updated for the launcher |

Result: **Phase 1 complete except T6, with T3 limited to the core auth tables**, plus **FR-01 from Phase 2**.

## Order of work

Each step is its own branch and PR. Merge order matters because each builds on the last.

### Step 0. Set up Claude in the repo (30 min)
- Copy `CLAUDE.md` to the repo root and `.claude/settings.json` into `.claude/`
- Add `CLAUDE.local.md` and `.claude/settings.local.json` to `.gitignore` (personal overrides)
- Install GitHub CLI and run `gh auth login` so Claude can open PRs and read CI results
- Commit on `chore/T1-claude-setup`, PR, merge

### Step 1. T3 core schema (30 to 45 min) — `feature/T3-core-schema`
- `users`: id uuid pk default gen_random_uuid(), email citext/text unique (store lowercased), password_hash, display_name, role (TRADER/ADMIN, default TRADER), created_at, updated_at
- `refresh_sessions`: id uuid, user_id fk, family_id uuid, token_hash char(64) unique, expires_at, used_at, revoked_at, replaced_by uuid null, created_at, user_agent, ip. Index on (user_id), (family_id)
- `audit_log`: id bigserial, user_id null, event_type, detail jsonb, ip, created_at. Index on (created_at)
- Optional: the remaining v1 tables from `db/README.md`
- Check: `./mvnw verify` (HorizonApplicationTests proves the migration applies)

### Step 2. T4 auth contract check (15 min) — same branch as step 3 or its own
- Endpoints: `POST /auth/register`, `POST /auth/login`, `POST /auth/logout`, `POST /auth/refresh`, `GET /auth/me`, `GET /auth/csrf`
- Schemas: `RegisterRequest {email, password, displayName}`, `LoginRequest {email, password}`, `UserResponse {id, email, displayName, role}`, `ProblemDetail`
- `npm run gen:api`

### Step 3. T7 auth backend (2 to 2.5 h) — `feature/T7-auth-backend`
Use plan mode first. Build in this order:
1. `User` entity + repository, `RefreshSession` entity + repository, `AuditLogService`
2. JWT: `spring-boot-starter-oauth2-resource-server` (Nimbus, version managed by Spring Boot) with a `BearerTokenResolver` that reads the `hz_access` cookie
3. `TokenService`: issue access JWT, create/rotate refresh tokens (SHA-256 hash stored), reuse detection revokes the family
4. `CookieService`: set/clear `hz_access` and `hz_refresh` with the flags in CLAUDE.md
5. `AuthController` + `AuthService`: register (auto-login after), login, logout, refresh, me
6. Validation: `@NotBlank` password → "Password is required." (TC001), email format, min 8 chars
7. Add `JWT_SIGNING_KEY` to `.env.example` (placeholder) and docker-compose env
Tests (MockMvc + Testcontainers):
- register then me → 200 (TC002)
- login wrong password → 401 and audit row
- me without cookie / with tampered cookie → 401 (TC003)
- POST without CSRF → 403 and audit row (TC004)
- refresh twice with the same old token → second is 401 and the family is revoked (TC005)
- logout then refresh → 401 (TC006)

### Step 4. T5 shadcn/ui (30 min) — `feature/T5-shadcn`
- `npx shadcn init`, then add the components listed above
- Restyle `AppShell` and `DisclaimerBanner` with the shadcn primitives

### Step 5. T8 auth UI (1.5 h) — `feature/T8-auth-ui`
- `(auth)/login` and `(auth)/register` forms with inline validation messages
- `client.ts`: on 401, call `/auth/refresh` once, retry the original request, else redirect to `/login`
- `AuthProvider` / `useSession` that loads `/auth/me`
- Guard in `(app)/layout.tsx`: loading state, redirect to `/login` when `/auth/me` fails
- Logout in the user menu → `POST /auth/logout` → `/login`
- Redirect logged-in users away from `/login` to `/dashboard`

### Step 6. Baseline UI (1 h) — `feature/T15-dashboard-shell`
- Sidebar nav: Dashboard, Markets, Portfolio, AI Advisor (disabled, "v2")
- Dashboard: portfolio value, cash balance, holdings table, watchlist card, all with a "Sample data" badge
- Markets and Portfolio pages as placeholders with the same shell

### Step 7. Verify and rehearse (30 min)
- `docker compose down -v && docker compose up --build -d`, then run the demo script start to finish
- Push, confirm CI green, take screenshots for the midterm report (Figures 4.1 to 4.3)

## Cut list if time runs short (cut from the bottom up)
1. Markets and Portfolio placeholder pages
2. Extra v1 tables in T3
3. Audit rows for logout (keep reuse and CSRF)
4. shadcn restyle of the existing shell (keep it for the new auth pages only)

Never cut: refresh rotation and reuse detection, HttpOnly cookies, the disclaimer banner, the tests.

## Review rule for tonight
Auth and migration PRs need two approvals under the team rules. Open the PRs tonight and ask Dev and Dmytro to review before the demo. If reviews are not in by demo time, demo from the latest feature branch rather than merging unreviewed.

**Outcome:** PRs #52 to #56 were opened and all pass CI, but reviews will not land before the
demo. The demo runs from `demo/auth-loop` and nothing unreviewed is merged into `main`.

## Progress log (Oct 27)

### Where the work is
- **Integration branch:** `demo/auth-loop` (cut from `main`). Each feature branch is merged into it
  with `--no-ff`: T3, T4, T7, T1, T5, T8, T15 and the T2 launcher. This is what the demo runs.
- **Feature PRs to `main`** (all CI green, no approvals yet):

| PR | Branch | Task |
|---|---|---|
| #52 | `feature/T3-core-schema` | T3 core auth schema (V2) |
| #53 | `feature/T4-auth-contract` | T4 auth contract in OpenAPI |
| #54 | `feature/T7-auth-backend` (base: T3) | T7 auth backend and tests |
| #55 | `chore/T1-claude-md` | T1 CLAUDE.md fix |
| #56 | `feature/T5-shadcn` | T5 shadcn/ui and restyled shell |

- **Pushed, no PR yet:** `feature/T8-auth-ui` (needs #53 and #56 in `main` first),
  `feature/T15-dashboard-shell` (rebased onto T8), `chore/T2-local-launcher` (independent).

### Steps
| Step | Status |
|---|---|
| 0. Claude in the repo | Done (#51 merged, #55 open) |
| 1. T3 core schema | Done (required tables only) |
| 2. T4 auth contract | Done |
| 3. T7 auth backend | Done |
| 4. T5 shadcn/ui | Done |
| 5. T8 auth UI | Done |
| 6. T15 baseline UI | Done: dashboard with "Sample data" cards, Markets and Portfolio placeholders, AI Advisor disabled ("v2") |
| 7. Verify and rehearse | To do: clean rebuild, run the demo script, screenshots for Figures 4.1 to 4.3 |

### What was built (for the report)
- **Auth (FR-01, NFR-01 to NFR-03):** register, login, logout, refresh and me. BCrypt passwords.
  A 15-minute HS256 JWT in the HttpOnly `hz_access` cookie. An opaque 7-day refresh token in
  `hz_refresh`, stored only as a SHA-256 hash. It rotates on every use, and reusing an old token
  revokes the whole family. Double-submit CSRF protection. Errors are RFC 7807 ProblemDetail.
- **Audit (NFR-09, T16 slice):** login failure, CSRF reject, refresh reuse and logout go to `audit_log`.
- **Frontend:** login and register forms with inline validation; a session guard on every app page;
  `client.ts` refreshes once on a 401 and retries, else redirects to `/login`; a user menu with logout.
  Built with shadcn/ui, it works in light and dark mode and at phone width.
- **Dashboard (T15, FR-04 UI only):** a greeting with the signed-in user's name, then portfolio value,
  cash balance, holdings value, a holdings table and a watchlist. All of it is labelled "Sample data"
  and typed from the OpenAPI `Portfolio` schema, so the real endpoint can be wired in with one change.
- **Disclaimer (NFR-08):** the practice-mode banner is on every authenticated page.
- **Tests and CI:** 23 backend tests pass against real Postgres (Testcontainers), 14 of them
  end-to-end auth tests covering TC001 to TC006. CI runs frontend lint, format, types, OpenAPI drift,
  build and audit; backend formatting and tests; AI service lint, tests and audit; and a secret scan.
- **Local run:** `Start Horizon.exe` (or `scripts/start-local.ps1`) starts Docker, the services and the
  frontend, then opens the browser.

### Known gaps and decisions
- **CI covers the backend, not the whole demo build.** The T8 and T15 frontend has passed all
  checks locally but has not run in GitHub Actions, because CI runs only on PRs and their PRs are blocked.
  The demo's "all green" run is PR #54's.
- **Backend clears the `XSRF-TOKEN` cookie on authenticated requests.** `client.ts` works around it.
  The fix (`NullAuthenticatedSessionStrategy`) changes the auth design, so it is deferred until after the demo.
- **Mobile:** the holdings table's P&L column needs a sideways scroll at phone width.
- **Next.js 16** generates an untracked `frontend/AGENTS.md` on every `next dev`; whether to keep it is undecided.

### After the demo
Get the PRs reviewed and merged in order (T3 → T7, T4, T5, then T8 → T15), fix the XSRF cookie,
build the real portfolio endpoint (FR-04) and the CoinGecko market service (FR-05, NFR-05),
and pick up T6 deployment.
