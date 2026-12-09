# db

PostgreSQL 16 (Docker locally, Neon in deployment). Schema changes happen
**only** through numbered Flyway migrations in `migrations/`. The backend packages
this folder onto its classpath and applies pending migrations on startup.

## Rules

- File names: `V<number>__<what>.sql`, e.g. `V2__core_schema.sql`, `V3__price_snapshots.sql`.
- Never edit a migration that has been merged to `main`. Fix forward with a new one.
- Tables and columns are `snake_case` and match the ERD (Figure 4), e.g. `holdings.asset_symbol`.
- Money is `NUMERIC(18,2)`; prices and coin quantities are `NUMERIC` with 8 decimal places. Never `float`.
- Timestamps are `TIMESTAMPTZ`.

## Migrations on `main`

| Migration | Adds                                                                                                  |
| --------- | ----------------------------------------------------------------------------------------------------- |
| V1        | Baseline (empty)                                                                                      |
| V2        | `users`, `refresh_sessions` (refresh token hashes and families, NFR-03), `audit_log` (NFR-09)         |
| V3        | Email verification: `users.email_verified_at`, `email_verification_tokens`                            |
| V4        | `bank_accounts` (Unit), `brokerage_accounts` (Alpaca), `deposits`                                     |
| V5        | `ledger_entries`: the wallet. Append-only; cash is the sum of a user's entries                        |
| V6        | `trades` and `holdings` (quantity and average cost per coin)                                          |
| V7        | `price_snapshots`: last good CoinGecko prices, the fallback when rate limited (NFR-05)                |
| V8        | `password_reset_tokens` (forgot password, F4)                                                         |
| V9        | `conversions` (coin to coin, F8); `trades.conversion_id` and `fee`                                    |
| V10       | `watchlist_items` (FR-09)                                                                             |
| V11       | `users.display_currency` (USD or CAD) and the `fx_rate` used on trades, conversions and deposits (G9) |
| V12       | `users.tour_seen_at` (guided tour, G10)                                                               |

The AI advisor's tables (`ai_advisor_logs`) come with version 2.
