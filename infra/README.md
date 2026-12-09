# infra

Local-only infrastructure helpers.

- `wiremock/` stubs external APIs for local dev and tests, so the CoinGecko Demo
  monthly cap (10,000 calls) is never spent on development.
  - Fixed data for `/ping`, `/coins/markets`, `/market_chart`, `/ohlc` and
    `/exchange_rates` (1 USD = 1.385 CAD) under `/coingecko/api/v3`.
  - Send header `X-Simulate: 429` to any CoinGecko path to get a rate-limit
    response (TC012 / TC026 fallback testing).
- Unit and Alpaca are not stubbed here: local runs use the real sandboxes, and the
  backend tests mock their clients.

Deployed hosting (Vercel / Render / Neon) is configured in each provider's
dashboard; see `docs/setup/deployment.md`.
