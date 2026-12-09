# Horizon: Build Roadmap

**Live site:** https://horizon.shahrez.com (Vercel frontend, Render backend, Neon Postgres)
**Owner:** Shahrez is building every task for now. The `owner:*` labels on the board are the
original team split and are not followed while the project runs solo.
**Status (Dec 8, 2026):** the full v1 trading loop is live. A new user can register, verify
their email, link a sandbox bank, fund a practice wallet that is credited instantly, buy and sell
crypto at live prices with an order review and a receipt, and follow their holdings, profit and
loss, allocation and value history on the dashboard and the Portfolio page. T18 checked that
loop end to end on the live site. Feedback round 1 (F1 to F8), the watchlist (FR-09, #124), the
admin page (FR-12, #125) and the demo account (#123) are merged. T19 ran all 43 test cases on
Dec 7 with no failures (#127, #128). Feedback round 2 (G1 to G10), T20 and T21 are merged. T17 was
dropped (Dec 8). Now: T22 documentation.

## Where every task stands

| Task | What | Status |
|---|---|---|
| T1 | Repo, PR template, CI skeleton | Done. Branch protection still off (needs GitHub Pro) |
| T2 | Docker Compose local stack | Done |
| T3 | Database migrations | Done: V1 to V7 (V6 trades and holdings, V7 `price_snapshots` for the NFR-05 fallback, #96) |
| T4 | OpenAPI contract | Done. `docs/openapi.yaml` is kept current with every endpoint change |
| T5 | Frontend scaffold, shadcn/ui | Done |
| T6 | Deployment | Done (Dec 2). See `docs/setup/deployment.md` |
| T7 | Auth backend | Done. CSRF is enforced on signed-in requests too (#81) |
| T8 | Auth UI | Done |
| T9 | Market data: CoinGecko, cache, fallback | Done (#63) |
| T10 | Market UI: asset page, chart, buy/sell panel | Done (#64, buy/sell panel in #90). Issue #37 can be closed |
| T11 | Bank link and wallet funding | Done (#82, #84, #85, #87). See "Funding design" below |
| T12 | Onboarding UI: link bank, fund wallet | Done (#83, #86) |
| T13 | Trade engine | Done (#89). See "Trading design" below |
| T14 | Trade UI: order review and receipt | Done (#90) |
| T15 | Portfolio dashboard | Done (#92): portfolio API, 30-day value history, dashboard and Portfolio page |
| T16 | Audit logging | Done: auth, CSRF, forbidden (#95), email verification, bank link, deposit and trade events (#89) |
| T17 | Spring Boot to FastAPI contract stub | Dropped for v1 (Dec 8): the advisor is v2. The FastAPI stub and `docs/contracts/advisor-v1.schema.json` stay for v2 |
| T18 | End-to-end integration on the deployed stack | Done (Dec 7). See "T18 results" below |
| T19 | Run v1 test cases, update traceability | Done (#127, #128). `docs/testing/test-report.md`: 43 cases, 39 Pass, 4 Not in v1 (AI advisor) |
| T20 | Security and concurrency test pass | Done (#140): `docs/testing/security-review.md` |
| T21 | Usability check | Done (#141): `docs/testing/usability-review.md`; TC030 passed with real first-time users |
| T22 | Documentation | In review: READMEs and test report brought up to date. The final report is written outside the repo |

## Funding design (T11, decided Dec 7)

- **Unit** (sandbox bank) gives each user a checking account with $10,000 of practice money.
  Linking it is the "link your bank" step (FR-02), and its balance caps how much a user can deposit.
- **The wallet is Horizon's own ledger** (`ledger_entries`, migration V5). A deposit debits the Unit
  account and is credited to the ledger at once, so the user can trade straight away. Cash is the
  sum of a user's ledger entries, which are never edited.
- **Alpaca** (Broker API sandbox) gets a matching ACH transfer that settles in the background
  (`BankingSettler`, every 60 s). If Alpaca rejects it, a reversal entry takes the credit back.
- **Why not Alpaca journals:** the sandbox only executes cash journals up to about $50. Larger
  ones wait for a manual approval that never comes.
- **What this means for T13:** trades are filled by Horizon against the ledger at live CoinGecko
  prices, not sent to Alpaca as orders.

## Trading design (T13 to T15, Dec 7)

- **Fills:** Horizon fills every order itself against the wallet ledger at the backend's cached
  CoinGecko price. The client never sends a price. Nothing goes to Alpaca.
- **One transaction per trade:** lock the user's row, then the holding row; check cash or coins;
  write the trade, a ledger entry (`TRADE_BUY` negative, `TRADE_SELL` positive) and the holding.
  Any failure rolls it all back. One user's orders run one at a time, even across instances.
- **Idempotency-Key:** made once when the order review opens. Same key and order returns the
  original receipt (200); same key with a different order is refused (409).
- **Rounding:** buying by dollar amount rounds the coin quantity down to 8 places. Totals round
  to the cent up for a buy and down for a sell. Orders under $0.01 are refused.
- **Refusals:** not enough cash or coins (422), stale prices (409). Both are audited.
- **Portfolio:** holdings valued at the cached prices with average cost and unrealized P&L. The
  value history is rebuilt from the ledger and trades at each day's close, so no daily snapshot
  job is needed.

## T18 results (Dec 7)

- **Live backend:** Render deployed the V7 commit (f450984), so V6 trades and V7
  `price_snapshots` are in production. Trades and portfolio answer on the live site.
- **Full loop, live:** a fresh account (TestAccount) registered, verified its email, linked the
  sandbox bank, deposited $10,000, bought and sold BTC and bought LTC. Receipts reload, and cash
  matches to the cent: $10,000 deposited, $6,300 bought, $1,299.82 sold, $4,999.82 left. Prices
  and charts are live from CoinGecko.
- **Full loop, local:** the same flow on the Docker stack, plus the oversell refusal, logout and
  the route guard.
- **Bugs found and fixed:**
  - #98: the first request after Render sleeps got Vercel's 502 after 120 s. Reads now retry
    while a "waking up" notice shows; writes are sent once (#101).
  - #99: the allocation chart said "1 assets" (#100).
  - #102: the performance chart used UTC days, so US users saw tomorrow's date in the evening.
    `/portfolio/history?tz=` now builds days in the browser's time zone (#103).

## Next steps

0. **Feedback round 1 (F1 to F8):** done and merged, F8 coin conversion included.
   #113 (transaction history) and #114 (realized P&L) are left for later.
1. **Feedback round 2 (G1 to G10):** done. order approved Dec 8 in
   `docs/plans/feedback-round-2.md`: G1 landing page and favicon, G2 dashboard wording and the
   price-freshness indicator, G3 account menu and sidebar, G4 admin IP blur, G5 + G6 chart zoom
   and Portfolio ranges, G7 holdings table, G8 light and dark theme, G9 CAD display (V11), G10
   guided tour (V12). The AI advisor (R2-18) and the R2-17 ideas are for later.
   All ten are merged (#131 to #139).
2. **T19 test cases and traceability:** done (#127; #126 fixed in #128).
3. **T20 security and concurrency pass:** done (#140). Every endpoint is checked for session,
   CSRF and role (`EndpointSecurityIntegrationTest`), and cross-user access and races were
   reviewed. No fixes were needed; findings and open risks in `docs/testing/security-review.md`.
4. **T21 usability check:** done (#141). Walkthrough, 7 fixes and an accessibility pass in
   `docs/testing/usability-review.md`. TC030 passed with several real first-time users.
5. **T17 FastAPI contract stub:** dropped for v1 (Dec 8); it only matters once the v2 advisor is
   built.
6. **T22 documentation, now:** READMEs and the test report are current. The final report is
   being written outside the repo.

## Known gaps

- `main` has no branch protection. PRs are squash-merged after CI passes.
- Market data falls back live → cache → `price_snapshots` → mock. Candles have no snapshot, so a
  chart can still show mock candles during a CoinGecko outage.
- The landing page keeps its "Sample data" portfolio preview on purpose. It is marketing, not a
  user's data. Every signed-in page now shows real data.
- The frontend has Vitest unit tests for the logic (amounts, currency, chart zoom, conversion,
  tour steps, data refresh and more: 75 tests). The screens themselves are checked by hand
  (T19, T21); there are no end-to-end browser tests.
- No Content-Security-Policy header yet, and the deposit lock is in memory, so one backend
  instance only (see `docs/testing/security-review.md`).
- A new account's performance chart starts the day after it is funded (one point per day, in
  the user's time zone).
- Locally, set `MAIL_PROVIDER=smtp` in `.env` so test sign-ups go to Mailpit
  (http://localhost:8025). With `resend`, fake test addresses bounce and hurt the sender's reputation.
- Render's free plan sleeps when idle. The first request after that takes about 2 minutes (the
  frontend shows a "waking up" notice and retries reads), and the deposit settler only runs while
  the backend is awake.

---

## History: auth demo sprint (Oct 27 to 28, 2026)

Kept for the midterm report. Everything here has since been merged to `main`.

**Goal:** a locally hosted shell of Horizon that demos the full auth loop.

| # | Demo step | Proves | Test case |
|---|---|---|---|
| 1 | Register a new account (show the "Password is required." error first) | Validation, BCrypt, account creation | TC001, FR-01 |
| 2 | Log in | Secure HttpOnly cookies set, redirect to dashboard | TC002, NFR-01 |
| 3 | Land on the dashboard with the disclaimer banner | App shell, NFR-08 | TC022 |
| 4 | Refresh the page, still logged in | Session survives reload; refresh token rotation | NFR-03 |
| 5 | Log out | Refresh session revoked, cookies cleared | TC006 |
| 6 | Open /dashboard directly, get sent to /login | Route guard, 401 handling | TC003 |
| 7 | Show the GitHub Actions run, all green, incl. auth tests | CSRF, reuse detection, logout revocation tests | TC004, TC005, TC006 |

**What was built:**
- **Auth (FR-01, NFR-01 to NFR-03):** register, login, logout, refresh and me. BCrypt passwords.
  A 15-minute HS256 JWT in the HttpOnly `hz_access` cookie. An opaque 7-day refresh token in
  `hz_refresh`, stored only as a SHA-256 hash, rotated on every use; reusing an old token revokes
  the whole family. Double-submit CSRF protection. Errors are RFC 7807 ProblemDetail.
- **Audit (NFR-09):** login failure, CSRF reject, refresh reuse and logout go to `audit_log`.
- **Frontend:** login and register forms with inline validation, a session guard on every app
  page, refresh-then-retry in `client.ts`, a user menu with logout. shadcn/ui, light and dark mode.
- **Dashboard (T15 shell):** cards labelled "Sample data" until the real endpoints existed.
- **Disclaimer (NFR-08):** the practice-mode banner on every authenticated page.
- **Tests and CI:** 23 backend tests against real Postgres (Testcontainers), including TC001 to TC006.

**Outcome:** the demo ran from the `demo/auth-loop` integration branch while PRs #52 to #56
waited for review. They were merged to `main` by Dec 1 (#52 to #65), and the XSRF cookie issue
found during the sprint was fixed in #70.
