# db

PostgreSQL 16 (Docker locally, Neon in deployment). Schema changes happen
**only** through numbered Flyway migrations in `migrations/`. The backend packages
this folder onto its classpath and applies pending migrations on startup.

## Rules

- File names: `V<number>__<what>.sql`, e.g. `V2__core_schema.sql`, `V3__price_snapshots.sql`.
- Never edit a migration that has been merged to `main`. Fix forward with a new one.
- Tables and columns are `snake_case` and match the ERD (Figure 4), e.g. `holdings.asset_symbol`.
- Money and quantities use `NUMERIC(20,8)` (crypto quantity) / `NUMERIC(18,2)` (cash). Never `float`.
- Timestamps are `TIMESTAMPTZ`.
- Any PR with a migration needs two approvals (Dev + Dmytro).

## Planned for v1 (task T3, owner Dmytro)

Columns marked **(contract)** are required by `docs/openapi.yaml`.

| Table              | Notes                                                                                                                         |
| ------------------ | ----------------------------------------------------------------------------------------------------------------------------- |
| `users`            | email unique, BCrypt hash, `display_name` **(contract)**, role (`TRADER`/`ADMIN`)                                             |
| `refresh_sessions` | token **hash**, `replaced_by`, `revoked_at`, expiry (NFR-03)                                                                  |
| `bank_accounts`    | one per user: Unit customer and account id, routing number, account `mask` (last 4 only) **(contract)**, status              |
| `brokerage_accounts` | one per user: Alpaca account id, ACH relationship id, status, `crypto_status`                                               |
| `portfolios`       | one per user, `cash_balance`                                                                                                  |
| `deposits`         | wallet funding: `bank_account_id`, `amount`, `idempotency_key` **unique**, Unit payment and Alpaca transfer ids, status **(contract)**                            |
| `holdings`         | `portfolio_id` + `asset_symbol` unique, `quantity`, `average_cost` **(contract)**                                             |
| `trades`           | side, quantity, price, total, `idempotency_key` **unique**, request hash to detect key reuse (FR-06, TC025)                   |
| `audit_log`        | trades and security events (NFR-09)                                                                                           |
| `price_snapshots`  | last good CoinGecko prices, fallback when rate limited (NFR-05, TC026). Not in the report's ERD; added by the tech stack plan |

Version 2 adds `watchlist_items` and `ai_advisor_logs`.
