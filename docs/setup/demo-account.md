# Demo account

A ready-made practice account for presentations. It has 30 days of trading history: two deposits
($7,000 and $3,000), buys across 14 coins, sells, and three coin-to-coin conversions. Every trade
is backdated and priced at that coin's real CoinGecko close at the time, so the Portfolio chart,
P&L, holdings, recent trades and receipts all show real market moves. BTC, ETH, SOL and DOGE are
on its watchlist (FR-09).

The backend creates it at startup when `DEMO_SEED_ENABLED=true`. It is off by default. The
password comes only from `DEMO_PASSWORD`; it is never in code or logs. The plan of trades is in
`backend/src/main/java/com/group6/horizon/demo/DemoPlan.java`.

| Variable | Meaning |
|---|---|
| `DEMO_SEED_ENABLED` | `true` to create the account at startup |
| `DEMO_EMAIL` | Its sign-in email, e.g. `demo@horizon.test` |
| `DEMO_PASSWORD` | Its password, 8 to 128 characters. Choose your own |
| `DEMO_RESET` | `true` deletes and rebuilds that one account, with history ending today |

If the account already exists and `DEMO_RESET` is not `true`, startup leaves it alone.

## Locally

Put the variables in a git-ignored `.env.demo` file (any `.env.*` file is ignored), then start the
backend with them:

```bash
set -a; . ./.env.demo; set +a
MAIL_PROVIDER=smtp DEMO_RESET=true docker compose up -d --build backend
docker compose logs backend | grep "Demo account"   # "Demo account ready: 24 trades, 3 conversions, ..."
```

Sign in at http://localhost:3000/login. Start the backend again without `DEMO_RESET=true` so later
restarts keep the account as it is.

## On the live site (Render)

1. In the backend service's Environment settings, add `DEMO_SEED_ENABLED=true`, `DEMO_EMAIL` and a
   strong `DEMO_PASSWORD`, plus `DEMO_RESET=true`.
2. Deploy (or restart). The log shows `Demo account ready: ...`.
3. Set `DEMO_RESET=false` (or remove it), so the next deploy doesn't rebuild it.

## Before a demo

The history ends on the day the account was built. Rebuild it the day before a demo
(`DEMO_RESET=true`, restart, then `false` again), so the chart covers the last 30 days and the latest
trades are recent.

## What the account can't do

- **Add money:** its linked bank is a placeholder with no Unit sandbox account behind it, so it
  shows a $0 bank balance and can't deposit more. It can still buy, sell and convert with its cash
  and coins.
- **Stay signed in through a reset:** a reset deletes the old account and creates a new one, so
  anyone signed in as the demo account is signed out.
