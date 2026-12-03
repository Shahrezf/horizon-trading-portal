# Horizon: Crypto Trading Portal with AI Advisor

INFO 4290 build of the INFO 4190 Group 6 design. Horizon is a **crypto-only,
practice-mode** trading portal: users register, open a sandbox bank account (Unit)
linked to a sandbox brokerage account (Alpaca), fund a simulated wallet, view live CoinGecko prices and place simulated
trades. **No real money moves, and nothing in the app is financial advice.**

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
ai-service/      FastAPI. Advisor contract stub in v1, full advisor in v2
db/migrations/   Flyway SQL migrations (the only way the schema changes)
docs/            OpenAPI contract, advisor contract, decisions, setup guides
infra/           Local-only helpers (WireMock stubs for CoinGecko)
scripts/         One-off setup scripts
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

docker compose up --build          # Postgres, backend :8080, AI service :8000, WireMock :8089

cd frontend && npm install && npm run dev   # http://localhost:3000
```

The home page should show **Backend: UP**. That proves the browser → Next.js
rewrite → Spring Boot path works.

Useful URLs: backend health http://localhost:8080/api/v1/health · Swagger
http://localhost:8080/swagger-ui.html (local Docker stack only) · AI service docs http://localhost:8000/docs

## Version 1 scope

FR-01 to FR-08 as one thin slice: register/login with HttpOnly cookie auth and
CSRF, Unit + Alpaca sandbox bank link, fund wallet, live prices with cached/mock fallback,
simulated buy/sell with order review and receipt, portfolio dashboard, disclaimer
everywhere, audit log. Version 2: watchlist, AI advisor, admin audit view, trade
history screen. Task breakdown T1 to T22 lives on the GitHub Projects board.

## How we work

See [CONTRIBUTING.md](CONTRIBUTING.md): branch names, Conventional Commits with
requirement IDs, PR reviews and required checks. Never commit secrets: only
`.env.example` is tracked.
