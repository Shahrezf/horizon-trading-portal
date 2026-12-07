# Horizon: Build Roadmap

**Live site:** https://horizon.shahrez.com (Vercel frontend, Render backend, Neon Postgres)
**Owner:** Shahrez is building every task for now. The `owner:*` labels on the board are the
original team split and are not followed while the project runs solo.
**Status (Dec 7, 2026):** the full v1 trading loop is live. A new user can register, verify
their email, link a sandbox bank, fund a practice wallet that is credited instantly, buy and sell
crypto at live prices with an order review and a receipt, and follow their holdings, profit and
loss, allocation and value history on the dashboard and the Portfolio page. What is left is
testing, hardening and documentation (T16 to T22).

## Where every task stands

| Task | What | Status |
|---|---|---|
| T1 | Repo, PR template, CI skeleton | Done. Branch protection still off (needs GitHub Pro) |
| T2 | Docker Compose local stack | Done |
| T3 | Database migrations | V1 to V6 done (V6: trades, holdings, trade ledger entries). Still missing: `price_snapshots` for the NFR-05 fallback (TC026) |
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
| T16 | Audit logging | Nearly done: auth, CSRF, email verification, bank link, deposit and trade events (#89). Gap: plain 403 "forbidden" responses are not audited yet |
| T17 | Spring Boot to FastAPI contract stub | Not started |
| T18 | End-to-end integration on the deployed stack | Not started |
| T19 | Run v1 test cases, update traceability | Not started |
| T20 | Security and concurrency test pass | Partial: auth tests TC001 to TC006 |
| T21 | Usability check | Not started |
| T22 | Documentation | Ongoing |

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

## Next steps

1. **T16 audit gap:** audit plain 403 "forbidden" responses, then close the issue.
2. **T3 gap:** add `price_snapshots` and save prices to it, so a CoinGecko outage serves the
   last saved prices before mock data (NFR-05, TC026). Or record it as a v2 item.
3. **T18 end-to-end on the live site:** the full loop on horizon.shahrez.com with a fresh
   account, including a buy, a sell and a receipt reload.
4. **T19 test cases and traceability:** run TC001 to TC031 and fill the traceability matrix.
   Backend tests already cover TC001 to TC010, TC013 to TC016, TC024 to TC026, TC029 and TC031.
5. **T20 security and concurrency pass:** CSRF, session and IDOR checks on every endpoint;
   concurrent-order tests already exist for the trade engine.
6. **T21 usability check:** a first-time user goes from sign-up to a first trade without help.
7. **T17 FastAPI contract stub** (for v2) and **T22 documentation** (READMEs, test report).

## Known gaps

- `main` has no branch protection. PRs are squash-merged after CI passes.
- The landing page keeps its "Sample data" portfolio preview on purpose. It is marketing, not a
  user's data. Every signed-in page now shows real data.
- The frontend has no automated tests yet; the trade and portfolio screens were checked by hand.
- A new account's performance chart starts the day after it is funded (one point per day).
- Locally, set `MAIL_PROVIDER=smtp` in `.env` so test sign-ups go to Mailpit
  (http://localhost:8025). With `resend`, fake test addresses bounce and hurt the sender's reputation.
- Render's free plan sleeps when idle. The first request after that takes about 2 minutes, and the
  deposit settler only runs while the backend is awake.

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
