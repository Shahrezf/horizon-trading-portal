# Horizon: Build Baseline and Setup Record

**Project:** Horizon, Crypto Trading Portal with AI Advisor (INFO 4290, Team 6)
**Repository:** https://github.com/Shahrezf/horizon-trading-portal (private, owner: Shahrez)
**Status as of Oct 26, 2026:** Baseline complete. Tasks T1 and T2 are done. CI is fully green. Feature work (T3 onward) has not started.

This document records the foundation work for the INFO 4290 build: what was set up, why, which versions are pinned, what went wrong and how it was fixed, and what comes next. It is the reference for team members and for Claude when picking up the project.

---

## 1. Source documents and precedence

Oldest to newest. When documents disagree, the newer one wins.

1. INFO 4190 Final Report (Aug 4, 2026): requirements FR-01 to FR-12, NFR-01 to NFR-10, test cases TC001 to TC031, diagrams, mockups
2. Technology Stack, Tool Selection and Implementation Plan: tool choices, risks and spikes
3. Software Development and Implementation: v1 scope, coding and review practices, tasks T1 to T22
4. INFO 4290 Midterm Project Report (due Oct 28, 2026): progress report template

Scope is **crypto-only, practice mode**. No real money moves. Every authenticated screen, trade confirmation, receipt and AI response shows the practice-mode / not-financial-advice disclaimer (NFR-08).

## 2. Team and roles

| Member | Role | Owns (v1 tasks) |
|---|---|---|
| Dev Khimasia | PM, Business Analyst, System Architect | T1, T4, T6, T16, T17, T18, T20 |
| Shahrez Fateh | Frontend / UI-UX Lead (repo owner) | T5, T8, T10, T12, T14, T15 (UI), T21 |
| Dmytro Poliak | Backend Integration Lead | T2, T3, T7, T9, T11, T13, T15 (API), T20 |
| Hersh Dhaliwal | Documentation and Research Lead | T19, T21, T22 |

**Critical path:** T1 → T2 → T3 → T7 → T11 → T13 → T14 → T18 → T19. Dmytro is on most of it, so T3 should start first.

## 3. Decisions made during setup

Where the Tech Stack plan and the Software Dev plan disagreed, the Software Dev plan (newer) won. Also recorded in the repo at `docs/decisions/0001-baseline-decisions.md`.

| Topic | Decision |
|---|---|
| Repo layout | `frontend/ backend/ ai-service/ db/migrations/ docs/` plus `infra/` for local WireMock stubs only |
| Flyway / migrations owner | Dmytro (T3), not Shahrez |
| First integration test, step 5 | Calls the FastAPI **v1 stub** (`source: "stub"`), since the advisor is v2 |
| AI fallback chain | FastAPI falls back model → LLM internally. Spring Boot calls FastAPI with a 5 s timeout and on timeout returns a template answer (`source: "template"`) and logs it |
| `price_snapshots` table | Added to T3. Needed for the CoinGecko fallback (NFR-05, TC026). Not in the 4190 ERD |
| Custom-domain fallback for cookies | Render Free supports custom domains; only cost is the domain itself |
| Spring Boot version | Stay on 3.5.x for v1. Spring Boot 4 is a major upgrade, a team decision for later |
| Next.js version | 16.4.2 (moved from 15.5.4 for security advisories) |
| Major dependency upgrades | Dependabot ignores major versions during v1. Majors are deliberate team decisions |
| OWASP Dependency-Check | Manual only until an `NVD_API_KEY` secret is added |
| Branch protection | Needs GitHub Pro on the **owner's** account (Shahrez). Until then: team rule, no direct pushes to `main` |

## 4. Repository structure

```
frontend/        Next.js 16 (TypeScript, Tailwind 4). Rewrites /api/* to the backend
backend/         Spring Boot 3.5 (Java 21, Maven wrapper). Single gateway to DB and external APIs
ai-service/      FastAPI. v1 contract stub; full advisor in v2
db/migrations/   Flyway SQL migrations (only way the schema changes)
docs/            OpenAPI contract, advisor contract, decisions, setup guides
infra/           WireMock stubs for CoinGecko (local only)
scripts/         setup-branch-protection.sh
.github/         CI, Dependabot, PR template, issue templates, CODEOWNERS
```

### What each part contains today

**Backend (`backend/`)**
- Feature packages under `com.group6.horizon`: `auth`, `bank`, `wallet`, `market`, `trade`, `portfolio`, `audit` (placeholders describing their task and requirements), plus `config` and `common`
- `SecurityConfig`: deny by default, stateless, CSRF via `CookieCsrfTokenRepository.withHttpOnlyFalse()` (the CSRF cookie is the one JS-readable cookie; auth cookies will be HttpOnly), 401 for unauthenticated requests
- Public endpoints: `GET /api/v1/health`, `GET /api/v1/auth/csrf`, `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, actuator health, Swagger
- Tests: `SecurityBaselineTest` (5 tests: health public, 401 without session, POST without CSRF rejected, CSRF passes filter, CSRF cookie readable) and `HorizonApplicationTests` (full app against a real Postgres via Testcontainers, proves migrations apply)
- Migrations live in `/db/migrations` and are packaged onto the classpath at build time
- Money and quantities: `BigDecimal` / `NUMERIC`, never floating point

**Frontend (`frontend/`)**
- App Router route groups: `(auth)` login/register, `(onboarding)`, `(app)` with the shared shell
- `components/disclaimer-banner.tsx` (NFR-08), `components/app-shell.tsx`, `components/system-status.tsx` (shows "Backend: UP")
- `lib/api/client.ts`: the only way to call the backend. Same-origin `/api/v1/...`, attaches CSRF header on state-changing calls, redirects to `/login` on 401, turns Render's cold-start HTML page into a friendly error
- `next.config.ts`: `/api/:path*` rewrite to `BACKEND_URL`, security headers
- ESLint (eslint-config-next 16 flat config, `react/no-danger` banned), Prettier, `tsc`, `npm run gen:api` (types from `docs/openapi.yaml`)

**AI service (`ai-service/`)**
- `GET /health`, `POST /v1/explain` returning a contract-valid stub
- `app/schemas.py` mirrors `docs/contracts/advisor-v1.schema.json`
- Tests (pytest), Ruff lint/format, pip-audit

**Database (`db/`)**
- `V1__baseline.sql`: enables `pgcrypto` only
- `db/README.md`: conventions and the planned T3 tables: `users`, `refresh_sessions`, `bank_accounts`, `brokerage_accounts`, `deposits`, `holdings`, `trades` (unique `idempotency_key`), `audit_log`, `price_snapshots`. v2 adds `watchlist_items`, `ai_advisor_logs`

**Docs (`docs/`)**
- `openapi.yaml`: health and CSRF endpoints so far (T4 adds the rest)
- `contracts/advisor-v1.schema.json`: Spring Boot ↔ FastAPI contract
- `decisions/0001-baseline-decisions.md`
- `setup/github-settings.md`, `setup/deployment.md`

**Local stack (`docker-compose.yml`)**
- `db` (Postgres 16), `backend` (:8080), `ai-service` (:8000), `wiremock` (:8089, fake CoinGecko so dev never uses the 10k/month cap)
- Root `.dockerignore` keeps `node_modules` and other heavy folders out of the backend build

## 5. Pinned versions

| Area | Version |
|---|---|
| Java | 21 (Temurin or Microsoft OpenJDK) |
| Spring Boot | 3.5.6 (springdoc 2.8.9, Spotless 2.43.0 with Google Java Format 1.22.0) |
| Maven | 3.9.11 via wrapper (`mvnw`), no install needed |
| Node.js | 22 (20.9+ works) |
| Next.js | 16.4.2, React 19.3.x, Tailwind 4, ESLint 9 (ESLint 10 not yet supported by Next plugins), Prettier 3.8.1 |
| Python | 3.12 |
| FastAPI / Starlette | 0.143.0 / 1.7.0 (Starlette pinned for security fixes) |
| PostgreSQL | 16 (Docker locally, Neon in deployment) |

## 6. CI/CD and repo automation

| Workflow / tool | What it does |
|---|---|
| `ci.yml`: `frontend` | npm install, ESLint, Prettier check, `tsc`, API types vs `docs/openapi.yaml`, build, `npm audit --omit=dev` (high/critical fail) |
| `ci.yml`: `backend` | Spotless format check, `mvnw verify` (unit + Testcontainers) |
| `ci.yml`: `ai-service` | Ruff, pytest, pip-audit |
| `ci.yml`: `secret-scan` | gitleaks over full history |
| `security.yml` | OWASP Dependency-Check, **manual only** (Actions → Dependency security → Run workflow), 30 min timeout |
| Dependabot | Weekly npm / maven / pip / actions / docker PRs. **Major versions ignored** |
| Pre-commit (`pre-commit install`) | gitleaks, Ruff, Prettier, Spotless, basic file checks |
| PR template | Requirement IDs, test case IDs, screenshots, migration/OpenAPI/disclaimer/secrets checklist |
| CODEOWNERS | Placeholder handles. Fill in real GitHub usernames |

**Status Oct 26:** all four CI jobs green on `main`.

## 7. Team workflow rules (from the Software Dev plan)

- `main` is always deployable. No direct pushes (team rule until branch protection is on)
- Branches: `feature/FR-06-trade-engine`, `fix/...`, `docs/...`. Rebase on `main`, squash-merge
- Commits: Conventional Commits with requirement ID, e.g. `feat(trade): reject duplicate idempotency key (FR-06)`
- Every PR: one approval from someone else. Auth, trade engine and migrations need two (Dev + Dmytro; if Dmytro authors, second is Shahrez or Hersh)
- Endpoint change → update `docs/openapi.yaml` in the same PR → `npm run gen:api`
- Schema change → new numbered migration, never edit a merged one
- Secrets: only `.env.example` is committed. Real values in Render / Vercel / GitHub secrets. A committed secret is treated as leaked: rotate immediately

## 8. Running it locally

**Install:** Git, Docker Desktop (needs CPU virtualization + WSL 2 on Windows), Node.js 22, Java 21, Python 3.12, then `pip install pre-commit`.
Maven is **not** needed (wrapper). Minimum to just run the app: Git, Docker Desktop, Node.

```
copy .env.example .env            (Mac/Linux: cp)
docker compose up --build         # first build 5 to 10 min
cd frontend && npm install && npm run dev
```

Check: http://localhost:8080/api/v1/health (backend UP), http://localhost:8000/health (AI UP), http://localhost:3000 shows **Backend: UP**.
Stop: Ctrl+C, then `docker compose down`.

Backend without Docker: `cd backend` then `mvnw spring-boot:run` (needs a Postgres). Tests: `mvnw verify` (needs Docker running).

**Verified Oct 26:** full stack runs locally on Dev's Windows machine; Backend: UP shown on localhost:3000 (integration test step 1 passed).

## 9. Problems hit during setup and their fixes

Useful for the midterm report's "Technical challenges and solutions" section.

| Problem | Cause | Fix | Status |
|---|---|---|---|
| `npm install` reported critical/high vulnerabilities | Next.js 15.5.4 affected by CVE-2025-66478 and PostCSS advisories | Upgraded to Next.js 16.4.2 and eslint-config-next 16 flat config | Resolved |
| `npm audit fix --force` broke ESLint | It downgraded eslint-config-next to v14, incompatible with ESLint 9 | Reinstalled clean with correct versions. Rule: never use `--force` | Resolved |
| 5 high findings remain in full `npm audit` | Dev-only tools (lint, type generation) | Not shipped to users; CI audits production deps only (`--omit=dev`) | Accepted |
| `mvn` not recognized | Maven not installed | Added Maven wrapper (`mvnw`); nobody needs Maven | Resolved |
| "JAVA_HOME not defined correctly" | JAVA_HOME missing / pointing at old JDK 17 | `setx JAVA_HOME "C:\Program Files\Microsoft\jdk-21.0.10.7-hotspot"`, open a new terminal | Resolved |
| CI failing on `main` after first push | GitHub repo had the original baseline; local fixes were never pushed to the team repo | Synced all fixes and pushed to `main` | Resolved |
| ai-service CI failed pip-audit | FastAPI 0.116.1 forced Starlette 0.47.3 (6 known CVEs) | FastAPI 0.143.0, Starlette pinned 1.7.0 | Resolved |
| Weekly "Dependency security" failure emails | OWASP scan downloads the NVD database; without API key it takes hours and fails | Made manual-only with timeout. Re-enable weekly after adding `NVD_API_KEY` | Resolved |
| Many Dependabot PRs failing CI | Major version bumps (Spring Boot 4, springdoc 3, ESLint 10, pytest 9, etc.) and PRs built on the old base | Closed with `@dependabot ignore this major version`; majors ignored in config | Resolved |
| Branch protection unavailable | Private repo needs GitHub Pro on the owner's account | Shahrez to get Pro via GitHub Student Developer Pack; team rule meanwhile | Open |
| Docker needs virtualization | WSL 2 requires CPU virtualization enabled | Check Task Manager → Performance → CPU; enable VT-x/AMD-V in BIOS if needed | Resolved (Dev) |

## 10. Task status (v1)

> **Out of date:** this table is the status as of Oct 26. For the current status of every task, see
> [`Horizon_Demo_Roadmap.md`](Horizon_Demo_Roadmap.md).

| Task | Description | Owner | Status |
|---|---|---|---|
| T1 | Repo, PR template, .gitignore, .env.example, CI skeleton | Dev | **Done** (branch protection pending Pro) |
| T2 | Docker Compose, run scripts, setup README | Dmytro | **Done** (delivered with baseline) |
| T3 | Database migrations incl. `price_snapshots` | Dmytro | Not started. **Next on critical path** |
| T4 | Draft OpenAPI contract for v1 endpoints | Dev | Not started. Unblocks frontend and backend |
| T5 | Frontend scaffold: shadcn/ui, shell, API client | Shahrez | Partly done (shell, disclaimer, API client exist; shadcn/ui not added) |
| T6 | Hosting and deployment (Vercel, Render, Neon) | Dev | Not started. Do early to test cookie auth through the proxy |
| T7 to T22 | See Software Dev plan task table | Various | Not started |

## 11. Open items and next steps

1. Shahrez applies for the GitHub Student Developer Pack, then turn on branch protection (`docs/setup/github-settings.md` or `scripts/setup-branch-protection.sh`)
2. Fill `.github/CODEOWNERS` with real GitHub usernames; confirm all collaborators have Write access
3. Create the GitHub Projects board: one issue per task T1 to T22 (Task issue template)
4. Start T3 (Dmytro) and T4 (Dev) in parallel; Shahrez continues T5 against the OpenAPI contract
5. T6 deployment, then run the cookie-through-proxy risk test from the Tech Stack plan
6. Sign up for a CoinGecko Demo API key (T9) and Unit + Alpaca Broker sandbox keys (T11)
7. Optional: free NVD API key → `NVD_API_KEY` repo secret → re-enable weekly OWASP scan
8. Midterm Project Report due Oct 28: sections 2, 3, 5, 6 and 7 can draw directly on this document

## 12. Notes for Claude

- Read this file first when resuming work on Horizon. The repo is the source of truth for code; this file is the source of truth for setup history and decisions
- Newest planning doc wins (see section 1). Respect the decisions in section 3 unless the team changes them
- Follow repo conventions: feature packages (controller/service/repository/dto), Conventional Commits with requirement IDs, OpenAPI updated with every endpoint change, new migrations only, no `dangerouslySetInnerHTML`, `BigDecimal`/`NUMERIC` for money
- Pin dependency versions and check them for security advisories before recommending. Do not suggest `npm audit fix --force`
- The user is on Windows (Command Prompt, GitHub Desktop). Give Windows commands and avoid trailing punctuation inside command examples
- Written work for submission should match the user's own style with minimal em dashes
