# Horizon: Build Roadmap

**Live site:** https://horizon.shahrez.com (Vercel frontend, Render backend, Neon Postgres)
**Owner:** Shahrez is building every task for now. The `owner:*` labels on the board are the
original team split and are not followed while the project runs solo.
**Status (Dec 7, 2026):** a new user can register, verify their email, link a sandbox bank,
fund a practice wallet that is credited instantly, and see live crypto prices and their real
cash on the dashboard. Trading (T13, T14) is next.

## Where every task stands

| Task | What | Status |
|---|---|---|
| T1 | Repo, PR template, CI skeleton | Done. Branch protection still off (needs GitHub Pro) |
| T2 | Docker Compose local stack | Done |
| T3 | Database migrations | Done so far: V1 baseline, V2 auth, V3 email verification, V4 banking, V5 wallet ledger. Trade and holdings tables come with T13 |
| T4 | OpenAPI contract | Done. `docs/openapi.yaml` is kept current with every endpoint change |
| T5 | Frontend scaffold, shadcn/ui | Done |
| T6 | Deployment | Done (Dec 2). See `docs/setup/deployment.md` |
| T7 | Auth backend | Done. CSRF is enforced on signed-in requests too (#81) |
| T8 | Auth UI | Done |
| T9 | Market data: CoinGecko, cache, fallback | Done (#63) |
| T10 | Market UI: asset page, chart, buy/sell panel | Asset pages and charts done (#64). Buy/sell panel comes with T14 |
| T11 | Bank link and wallet funding | Done (#82, #84, #85, #87). See "Funding design" below |
| T12 | Onboarding UI: link bank, fund wallet | Done (#83, #86) |
| T13 | Trade engine | **Next.** Fills orders against Horizon's own ledger |
| T14 | Trade UI: order review and receipt | After T13 |
| T15 | Portfolio dashboard | Dashboard shows real wallet cash (#85). Holdings, P&L history and the Portfolio page wait for T13 |
| T16 | Audit logging | Partial: auth, email verification, bank link and deposit events. Trade events come with T13 |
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

## Next steps

1. **T13 trade engine:** buy and sell crypto at the live price, all in one database transaction
   with row locks and an Idempotency-Key. Adds the trade and holdings tables, ledger entries for
   trades, and trade audit events (T16).
2. **T14 trade UI:** buy/sell panel on the asset page, order review modal and receipt, all with
   the practice-mode disclaimer.
3. **T15 portfolio:** holdings valued at current prices, P&L, the Portfolio page, and the
   performance chart.
4. Then T18 to T22: end-to-end run on the live site, test cases and traceability, security and
   concurrency pass, usability check, documentation.

## Known gaps

- `main` has no branch protection. PRs are squash-merged after CI passes.
- The landing page keeps its "Sample data" portfolio preview on purpose. It is marketing, not a
  user's data.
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
