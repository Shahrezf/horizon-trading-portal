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

## Run it on your own machine

The whole system runs locally with Docker. You need about 10 minutes, most of it for the first
build. Commands are shown for **PowerShell** (Windows) and **bash** (macOS, Linux or Git Bash).

### 1. Install

- [Git](https://git-scm.com/downloads)
- [Docker Desktop](https://www.docker.com/products/docker-desktop/), running
- [Node.js](https://nodejs.org/) 22 LTS (20.9 or newer works)

Java 21 and Python 3.12 are only needed to run the backend or AI service tests outside Docker
(see [backend/README.md](backend/README.md) and [ai-service/README.md](ai-service/README.md)).

### 2. Get the code and create `.env`

```powershell
git clone https://github.com/Shahrezf/horizon-trading-portal.git
cd horizon-trading-portal
Copy-Item .env.example .env
```

```bash
git clone https://github.com/Shahrezf/horizon-trading-portal.git
cd horizon-trading-portal
cp .env.example .env
```

Open `.env` in a text editor and set **`JWT_SIGNING_KEY`**. The backend will not start without it.
Generate a value with one of these and paste it after the `=`:

```powershell
$b = New-Object byte[] 48; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
```

```bash
openssl rand -base64 48
```

Everything else in `.env` has a working local default:

| Setting | Default | Change it if |
| --- | --- | --- |
| `COINGECKO_BASE_URL`, `COINGECKO_API_KEY` | Live CoinGecko prices on the free public tier | Prices pause often: add a free Demo key from [coingecko.com/en/api](https://www.coingecko.com/en/api). To work offline, clear `COINGECKO_BASE_URL` and sample prices come from the local WireMock stub |
| `MAIL_PROVIDER=smtp` | Emails go to Mailpit, a local inbox at http://localhost:8025 | Leave as is |
| `UNIT_API_TOKEN`, `ALPACA_BROKER_KEY`, `ALPACA_BROKER_SECRET` | Empty | You want to link a bank and deposit (step 5). Without them, use the demo account (step 6) |

Never commit `.env`. Only `.env.example` is tracked.

### 3. Start the backend services

```bash
docker compose up --build -d
```

This starts Postgres, the Spring Boot backend (:8080), the AI service stub (:8000), Mailpit
(:8025) and WireMock (:8089). The first build downloads dependencies and takes a few minutes. The
backend is ready when http://localhost:8080/api/v1/health shows `"status":"UP"`
(`docker compose logs -f backend` shows its progress).

### 4. Start the website

```bash
cd frontend
npm ci
npm run dev
```

Open http://localhost:3000.

**Windows shortcut:** steps 3 and 4 in one go, including starting Docker Desktop and opening the
browser: `powershell -ExecutionPolicy Bypass -File scripts\start-local.ps1`

### 5. Use it

1. Click **Start practicing** and create an account (any email works locally, for example
   `you@example.test`).
2. Open Mailpit at http://localhost:8025, open "Confirm your email for Horizon" and click
   **Verify my email**.
3. **Link your practice bank.** This needs free sandbox keys in `.env`:
   - Unit: an organisation API token from the Unit sandbox dashboard (`app.s.unit.sh`) as
     `UNIT_API_TOKEN`.
   - Alpaca: a Broker API sandbox key and secret (`broker-app.sandbox.alpaca.markets`) as
     `ALPACA_BROKER_KEY` and `ALPACA_BROKER_SECRET`.

   After editing `.env`, restart the backend: `docker compose up -d backend`. Linking can take a
   minute or two.
4. Add practice money, follow the guided tour, then open **Markets**, pick a coin and make a trade.

### 6. No sandbox keys? Use the demo account

The demo account comes with practice cash and 30 days of trades, so you can try trading, the
portfolio and the charts without Unit or Alpaca. Add these to `.env` (choose your own password),
then restart the backend with `docker compose up -d backend`:

```
DEMO_SEED_ENABLED=true
DEMO_EMAIL=demo@horizon.test
DEMO_PASSWORD=choose-a-password
```

Sign in with that email and password at http://localhost:3000/login. Details:
[docs/setup/demo-account.md](docs/setup/demo-account.md). To see the admin page, put a registered
account's email in `ADMIN_EMAILS` and restart the backend ([docs/setup/admin.md](docs/setup/admin.md)).

### 7. Stop

Press Ctrl+C in the website window, then run `docker compose down`. Your data is kept. Add `-v`
(`docker compose down -v`) only if you want to wipe the local database.

### Troubleshooting

| Problem | Fix |
| --- | --- |
| Backend keeps restarting or health never shows UP | `JWT_SIGNING_KEY` is empty in `.env`. Set it, then `docker compose up -d backend` |
| "Port is already allocated" | Something else uses 3000, 5432, 8080, 8000, 8025 or 8089. Stop it, or stop an older Horizon with `docker compose down` |
| Linking the bank fails | The Unit or Alpaca keys are missing or wrong. Check `docker compose logs backend`, or use the demo account |
| "Prices are paused" | CoinGecko rate-limited the free tier. Wait two minutes, or add a Demo API key |
| No verification email | Check Mailpit (http://localhost:8025), not your real inbox |
| `npm ci` fails on Windows with EPERM | Another dev server holds files open. Close it and run `npm ci` again |

Useful URLs: backend health http://localhost:8080/api/v1/health · API docs (Swagger)
http://localhost:8080/swagger-ui.html · Mailpit http://localhost:8025 · AI service docs
http://localhost:8000/docs

### For contributors

Install the git hooks once (secret scan and formatters on every commit): `pip install pre-commit`,
then `pre-commit install`. Tests and checks for each part are in its own README.

## Using Horizon

A short user guide. Everything is practice money: no real money moves, and nothing in Horizon is
financial advice.

1. **Create an account.** Open the site, choose **Start practicing**, register, then open the link
   in the verification email (locally it is in Mailpit at http://localhost:8025) and log in.
2. **Link the practice bank and fund the wallet.** Onboarding has two steps: **Link bank** connects
   a Unit sandbox account holding $10,000 of practice money, then **Fund wallet** moves any amount
   up to that balance into your wallet when you choose **Add funds**. The money is available at once.
3. **Take the tour.** A short guided tour starts on your first sign-in. Skip it any time and run it
   again from **Settings > Restart the tour**.
4. **Find a coin.** **Markets** lists 30 coins at live prices. Search or sort, then open a coin to
   see its chart (live, 1D to 3M, drag to zoom). **Watch** adds it to the watchlist on your
   dashboard.
5. **Trade.** On a coin's page pick **Buy**, **Sell** or **Convert** (swap one coin for another),
   enter the amount in dollars (USD or CAD, as set in Settings) and choose **Review order**. Nothing happens until you
   confirm on the review screen. You then get a receipt, which stays under your recent trades.
6. **Follow your portfolio.** The **Dashboard** shows your cash, coin value and watchlist. The
   **Portfolio** page shows each holding with its average cost, profit and loss, the allocation
   chart and your value over 7 days, 1 month or 3 months.
7. **Make it yours.** In **Settings** change your display name, theme (light, dark or system),
   currency (USD or CAD) and password, or **Sign out everywhere** to end every session.
8. **Admin (optional).** Accounts listed in `ADMIN_EMAILS` get an **Admin** page with the audit log
   of security events and a reset for the demo account.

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
