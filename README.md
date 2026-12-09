# Horizon: Crypto Trading Portal with AI Advisor

INFO 4290 build of the INFO 4190 Group 6 design. Horizon is a **crypto-only,
practice-mode** trading portal: users register, open a sandbox bank account (Unit)
linked to a sandbox brokerage account (Alpaca), fund a simulated wallet, view live CoinGecko prices and place simulated
trades. **No real money moves, and nothing in the app is financial advice.**

Live: https://horizon.shahrez.com (frontend on Vercel, backend on Render, database on Neon).

## What it does

- **Account:** register, verify your email, log in, forgot password, change password, sign out
  everywhere. Settings for display name, theme (light, dark, system) and currency (USD or CAD).
- **Onboarding:** link a practice bank and fund the wallet, then a guided tour of the app.
- **Markets:** 30 coins at live CoinGecko prices, with search, sort, live and 1D to 3M charts with
  zoom, and a price-freshness indicator. Falls back to cached prices when CoinGecko is limited.
- **Trading:** buy, sell and coin-to-coin conversion with an order review and a receipt. Orders
  fill at the live price against Horizon's own ledger.
- **Portfolio:** holdings, average cost, profit and loss, allocation, recent trades and value
  history (7D, 1M, 3M). Watchlist on the dashboard.
- **Admin:** audit log viewer and a demo-data reset for `ADMIN_EMAILS` accounts.
- **Security:** HttpOnly cookie sessions with refresh-token rotation, CSRF on every write,
  login rate limits and an audit log of security events.

## Team

| Member         | Role                                                |
| -------------- | --------------------------------------------------- |
| Dev Khimasia   | Project Manager, Business Analyst, System Architect |
| Shahrez Fateh  | Frontend / UI/UX Lead                               |
| Dmytro Poliak  | Backend Integration Lead                            |
| Hersh Dhaliwal | Documentation and Research Lead                     |

## Repository layout

```
frontend/        Next.js (TypeScript, Tailwind). Rewrites /api/* to the backend
backend/         Spring Boot 3 (Java 21). The single gateway to DB and external APIs
ai-service/      FastAPI. Advisor contract stub only; the advisor itself is v2
db/migrations/   Flyway SQL migrations (the only way the schema changes)
docs/            OpenAPI contract, roadmap, setup guides, test reports
infra/           Local-only helpers (WireMock stubs for CoinGecko)
scripts/         Setup scripts and start-local.ps1 (boots the whole stack on Windows)
```

## Prerequisites

- Docker Desktop
- Node.js 22 (20+ works)
- Java 21 (Temurin). Maven is not needed: the backend uses the Maven wrapper (`mvnw`)
- Python 3.12
- `pip install pre-commit` (for the git hooks)

## Quick start

```bash
git clone <repo-url> && cd <repo>
cp .env.example .env               # fill in keys later; defaults work locally
pre-commit install                 # secret scan + formatters on every commit

docker compose up --build -d       # Postgres, backend :8080, AI service :8000, WireMock :8089, Mailpit :8025

cd frontend && npm install && npm run dev   # http://localhost:3000
```

On Windows, `powershell -File scripts\start-local.ps1` does all of this and opens the browser.

Register an account at http://localhost:3000/register. With `MAIL_PROVIDER=smtp` (the default in
`.env.example`), the verification email lands in Mailpit at http://localhost:8025, not a real
inbox. A demo account with 30 days of history and an admin account are optional: see
[demo-account.md](docs/setup/demo-account.md) and [admin.md](docs/setup/admin.md).

Useful URLs: backend health http://localhost:8080/api/v1/health · Swagger
http://localhost:8080/swagger-ui.html (local Docker stack only) · Mailpit http://localhost:8025 ·
AI service docs http://localhost:8000/docs

## Scope and status

Version 1 delivers FR-01 to FR-08, plus the watchlist (FR-09) and the admin page (FR-12), which
were planned for version 2. Version 2 is the AI advisor (FR-10, FR-11) and a full trade history
page. Tasks T1 to T22 are on the GitHub Projects board; their status is in
[docs/Horizon_Demo_Roadmap.md](docs/Horizon_Demo_Roadmap.md).

Testing: [test report](docs/testing/test-report.md) (TC001 to TC043, with traceability),
[security review](docs/testing/security-review.md) and
[usability review](docs/testing/usability-review.md).

## How we work

See [CONTRIBUTING.md](CONTRIBUTING.md): branch names, Conventional Commits with
requirement IDs, PR reviews and required checks. Never commit secrets: only
`.env.example` is tracked.
