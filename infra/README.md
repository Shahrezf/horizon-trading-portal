# infra

Local-only infrastructure helpers.

- `wiremock/` stubs external APIs for local dev and tests, so the CoinGecko Demo
  monthly cap (10,000 calls) is never spent on development.
  - `GET /coingecko/api/v3/ping` and `/coins/markets` return fixed data.
  - Send header `X-Simulate: 429` to any CoinGecko path to get a rate-limit
    response (TC012 / TC026 fallback testing).
- T11 adds Unit and Alpaca sandbox stubs here for tests and offline dev; the real
  sandboxes stay the default for manual testing.

Deployed hosting (Vercel / Render / Neon) is configured in each provider's
dashboard; see `docs/setup/deployment.md`.
