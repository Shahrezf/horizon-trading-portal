# infra

Local-only infrastructure helpers.

- `wiremock/` stubs external APIs for local dev and tests, so the CoinGecko Demo
  monthly cap (10,000 calls) is never spent on development.
  - `GET /coingecko/api/v3/ping` and `/coins/markets` return fixed data.
  - Send header `X-Simulate: 429` to any CoinGecko path to get a rate-limit
    response (TC012 / TC026 fallback testing).
- Add Plaid stubs here only if the real Plaid Sandbox becomes a problem; the
  Sandbox itself is free and is the default.

Deployed hosting (Vercel / Render / Neon) is configured in each provider's
dashboard; see `docs/setup/deployment.md`.
