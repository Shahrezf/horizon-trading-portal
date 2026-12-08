# Feedback round 1: review and plan

Written Dec 7, 2026, after T18, before T19. Every item below is feasible. None changes the
money rules in CLAUDE.md except item 5, which extends the trade engine (its design is written up
below).

**Status:** Shahrez approved the build order on Dec 7. F1 is merged (#116). On Dec 7 he chose to
bundle the remaining steps: F2 alone, then F3 + F4 + F5 in one branch, then F6 + F7 in one branch.
F2 to F7 are merged (#117, #118, #119). The F8 design was reviewed and agreed on Dec 7 (item 5) and built on
`feature/F8-coin-conversion`.

## Build order (approved)

Work top to bottom, one bundle at a time: one branch and one PR per bundle, with one commit per
step inside it (each with its own step and FR IDs) and every issue closed by the PR. Run the CI checks in
CLAUDE.md for every area the step touches. Merge only when Shahrez says so, after CI is green
(squash, delete the branch). Then sync `main` and rebuild the local backend before the next step.

| Step | Issue | Branch | Feedback item | Size |
|---|---|---|---|---|
| F1 | #105 | `feature/F1-coin-position-card` (merged, #116) | 4. Your position on the coin page | S |
| F2 | #106 | `feature/F2-trade-slider-quick-amounts` | 3. Slider + 6. quick-amount buttons, plus Vitest | S–M |
| F3 | #107 | `feature/F3-F5-auth-and-settings` | Extra: rate-limit failed logins | S |
| F4 | #108 | same branch as F3 | 8. Forgot password (V8) | M |
| F5 | #109 | same branch as F3 | 7. Settings page | M |
| F6 | #110 | `feature/F6-F7-markets-and-live-chart` | 1. 30 coins, markets search and sort | M |
| F7 | #111 | same branch as F6 | 2. Live chart view and zoom | M |
| F8 | #112 | `feature/F8-coin-conversion` | 5. Coin-to-coin conversion (V9), after a design review | L |
| later | #113 | `feature/F9-transaction-history` | Extra: full transaction history page | M |
| later | #114 | `feature/F10-realized-pnl` | Extra: realized P&L | M |

Then T19 to T22 as planned. The new endpoints from F3, F4, F5, F7 and F8 add test cases to T19 and
T20. The mobile layout and "Welcome back" notes are on the T21 issue (#48).

**Rules that matter here**
- F1, F2 and F8 all edit the trade panel and coin page, and F3, F4 and F5 all edit `AuthService`,
  so keep to the order and don't run steps in parallel.
- Migration numbers: F4 takes **V8**, F8 takes **V9**. If the order changes, take the next free
  number. Never edit a migration that is on `main`.
- Any endpoint change: update `docs/openapi.yaml` in the same commit, then `npm run gen:api`.
- **F8 extends the T13 trading design.** Shahrez agreed the design in item 5 on Dec 7. Build it as
  written there; ask before changing any of it.
- Locally, start the backend with `MAIL_PROVIDER=smtp docker compose up -d backend` so test emails
  go to Mailpit (F4 sends emails).
- Commits: Conventional Commits with the step and FR, e.g.
  `feat(trade-ui): amount slider and quick-amount buttons (F2, FR-06)`, ending with `Closes #106`.
  No "Generated with Claude Code" footer in PR bodies.

## Summary

| # | Change | Size | Backend | Frontend | Schema | Order |
|---|---|---|---|---|---|---|
| 4 | Show "you own X coins, worth $Y" on the coin page | S | none | yes | no | 1 |
| 3 | Buy/sell slider (cash or coins held) | S | none | yes | no | 2 |
| 6 | Quick-amount buttons ($5, $10, $50, $100, $1,000) | S | none | yes | no | 2 (with 3) |
| 1 | Top 30 coins | M | yes | yes | no | 3 |
| 2 | Chart zoom and a live view | M | small | yes | no | 4 |
| 8 | Forgot password (email reset link) | M | yes | yes | V8 | 5 |
| 7 | Account settings page (name, password, sign out everywhere) | M | yes | yes | no | 6 |
| 5 | Coin-to-coin conversion | L | yes | yes | V9 | 7 (last) |

Items 3, 4 and 6 all touch `components/trade/trade-panel.tsx` or the coin page, so they run one
after another, not in parallel. Items 7 and 8 both touch `AuthService`, so they run one after
another as well.

---

## 4. Show what you own on the coin page

**Today:** the trade panel's Sell tab says "You hold: 0.0054 BTC". The Buy tab and the rest of the
page say nothing about the holding.

**Plan**
- Add a "Your position" card on `/markets/[symbol]`, above the trade panel or beside the price
  header: quantity, value at the live price, average cost, unrealized P&L in dollars and percent,
  and share of the portfolio. Data comes from `GET /portfolio` (already loaded elsewhere), matched
  by symbol. No new endpoint.
- If the user holds none, show "You don't own any BTC yet" with the cash available.
- Show "You own 0.0054 BTC (≈ $261.50)" on both the Buy and Sell tabs.
- The card refreshes after a trade. The receipt flow navigates away, so it reloads anyway.

**Done when:** the coin page clearly shows quantity and USD value. Holding nothing shows the empty
state. Lint, tsc and build pass.

## 3. Buy/sell slider

**Plan**
- Add the shadcn/ui Slider (Radix). It isn't in `components/ui` yet, so add it with an exact
  pinned version.
- **Buy:** 0 to the cash balance, in dollars. **Sell:** 0 to the coins held, as a quantity.
- Steps: 0 to 100 percent with snap points at 25, 50, 75 and 100, plus fine steps. The amount box
  and the slider stay in sync both ways: typing moves the slider, and sliding fills the box.
- Respect the existing rules: buys round the coin quantity down to 8 places, sells at 100 percent
  send the exact held quantity (so "Max" never leaves dust), and amounts under $0.01 are refused.
- Keyboard accessible (arrow keys, Page Up and Down) with an `aria-valuetext` such as "50 percent,
  $1,119.25".

**Note:** the money maths must use the decimal strings from the API, not floats. Put it in a small
helper in `lib/` with unit tests. The frontend has no test runner yet, so add Vitest. That also
closes the "no frontend tests" known gap.

## 6. Quick-amount buttons

**Plan**
- A row of chips under the amount box: **+$5, +$10, +$50, +$100, +$1,000**. Each adds to the
  amount, as requested. A "Clear" chip resets it, and "Max" stays as it is.
- Buy: dollars added to the amount to spend, capped at the cash balance. Chips that would go past
  the cash are disabled.
- Sell: the dollar value is converted to coins at the shown price and capped at the holding.
  Chips work in either the USD or the coin input mode.
- Shares the helper and tests with item 3.

**Open question:** should the chips add (as asked) or set the amount? Adding is planned. It's
simple to switch.

## 1. Top 30 coins

**Today:** 10 coins in the `TrackedAsset` enum. Prices for all of them come from one batched
CoinGecko `/coins/markets` call, refreshed every 2 minutes. Candles are fetched per coin on demand
and cached for 10 minutes.

**Feasibility:** good. The batched call returns up to 250 coins per request, so 30 coins cost the
same quota as 10. Candles are only fetched for coins someone opens. There's no schema change:
`symbol` columns are plain text and the enum is the allow-list.

**Plan**
- Use a **fixed list** of 30, chosen now by market cap, not a live "top 30". A live list would let a
  coin drop out while users still hold it, and then it couldn't be priced or sold.
- Leave out stablecoins (USDT, USDC, DAI and similar: trading them is pointless at $1) and
  wrapped or staked duplicates (WBTC, stETH, WETH). Pick the list from CoinGecko's top 40 on the
  day.
- Backend: add the 20 coins to `TrackedAsset` with their CoinGecko ids and mock prices. Add
  WireMock stubs for the new ids (markets and OHLC). Update `MockMarketData` if it is keyed by coin.
- Frontend: the Markets page needs **search and sorting** (name, price, 24h change, market cap) once
  there are 30 rows. The dashboard's "Top movers" already picks from the list. Coin logos come
  from CoinGecko's `imageUrl`, so no assets are needed.
- Update the landing page copy ("Bitcoin, Ethereum and eight more coins") and `openapi.yaml`
  examples.

**Done when:** all 30 are listed, priced, chartable and tradable locally and live. Backend tests
that count coins are updated.

## 2. Chart zoom and a live view

**Today:** ranges 1D, 7D, 1M, 3M from CoinGecko OHLC candles (1D is 30-minute candles). The live
price refreshes every 2 minutes (`markets-ttl: 2m`). The chart doesn't show the latest live price as
a point.

**Plan**
- **Live range:** a new "Live" tab, selected by default on the coin page. It shows the last few
  hours of 1D candles plus a **live tail**: every 60 seconds the page polls
  `GET /market/assets/{symbol}`, and each new price (with its `asOf` time) is added as a point, with
  a pulsing dot and a price label at the latest point. Points are kept in memory while the page is
  open.
- **Zoom:** drag across the chart to zoom into that time window, double-click or "Reset zoom" to
  go back, and use the mouse wheel or pinch to zoom on the time axis. Recharts supports this with a
  reference-area selection; no new library is needed. The 1D, 7D, 1M and 3M buttons stay.
- **Finer intraday data:** CoinGecko's `/market_chart?days=1` gives 5-minute points, which are
  better than 30-minute candles for zooming in. Add `GET /market/assets/{symbol}/series?days=1`
  (cached 2 to 5 minutes) or extend the OHLC endpoint. Update `openapi.yaml` and run `gen:api`.

**Limits to agree:** the backend price can't refresh much faster than every 2 minutes on the free
CoinGecko plan. The demo key allows about 10,000 calls a month. Prices are only fetched when
someone is using the site (and Render sleeps when idle), so real use is far below that. But a tab
left open all day would use about 21,600 calls a month at the current 2 minutes, or 43,000 at 1
minute. Polling every 60 seconds from the browser is fine, because the backend serves the cached
price; new values appear about every 2 minutes. The "Live · 4:00 PM" badge already shows the time
of the latest price. Keep `markets-ttl` at 2 minutes, and consider pausing the poll when the tab is
hidden (`document.visibilityState`).

## 8. Forgot password (email reset link)

**Plan** (reuses the email-verification pattern from V3)
- **V8 migration** `password_reset_tokens`: id, user_id, SHA-256 token hash (unique, hex check),
  created_at, expires_at (1 hour), used_at, invalidated_at.
- `POST /auth/password/forgot` `{ email }`: **always 202**, whether the account exists or not
  (no account enumeration). If it exists, invalidate earlier tokens and email a single-use link
  `/reset-password?token=...`. Rate limited per email and per IP (reuse the resend limiter: one a
  minute, five an hour), returning 429 `RATE_LIMITED`.
- `POST /auth/password/reset` `{ token, newPassword }`: checks the token (unused, not expired,
  not invalidated), sets the new BCrypt hash, marks the token used, **revokes every refresh
  family** (signs out all devices), and audits `PASSWORD_RESET`. A bad or expired token gets a
  400 with a clear message.
- Both endpoints are public, so add them to `SecurityConfig` explicitly. CSRF still applies.
- Frontend: a "Forgot password?" link on the login page, plus `/forgot-password` ("If an account
  exists, we sent a link") and `/reset-password` (new password and confirm) pages in `(auth)`.
- Email via the existing `EmailSender` (Resend live, Mailpit locally).
- Tests: token single use, expiry, unknown email still 202, sessions revoked, rate limit. These
  feed T19 and T20.

## 7. Account settings page

**Plan:** a `/settings` page in `(app)`, linked from the user menu.
- **Profile:** change display name: `PATCH /auth/me` `{ displayName }`, same validation as
  register. Email is shown read-only. Changing the email needs a re-verification flow, so it's left
  for later unless wanted.
- **Password:** change password: `POST /auth/password` `{ currentPassword, newPassword }`. Checks
  the current password with BCrypt, then sets the new hash, revokes all other refresh families,
  issues a fresh session for this browser, audits `PASSWORD_CHANGED`, and optionally emails "your
  password was changed". A wrong current password gets 400 on the field and is audited like a
  failed login.
- **Sessions:** "Sign out of all devices" revokes every refresh family, then logs out here.
- **Linked bank:** shows Unit Sandbox Bank ••8995 and the bank balance. Read-only, using the
  existing `GET /bank/accounts`.
- **Appearance:** theme (light, dark or system), if a toggle doesn't already exist.
- Optional, worth discussing: **reset practice account** (start over with a fresh $10,000). The
  ledger is append-only, so this writes reversal entries and zeroes holdings through a
  `RESET` trade record. It's useful for a practice app but touches the money design, so only do it
  if wanted.
- Endpoint changes go in `openapi.yaml` in the same commit, then `gen:api`.

## 5. Coin-to-coin conversion (e.g. SOL → BTC)

**Feasibility:** yes. Trades already fill in-house against the ledger at live CoinGecko prices, so
a conversion is "sell A, buy B" in **one transaction** at the same price snapshot. This **extends the
T13 trading design**, which CLAUDE.md says not to change without asking.

**Agreed with Shahrez on Dec 7**, after looking at how Coinbase, Binance, Kraken and Robinhood do it:

| Question | Decision | Why |
|---|---|---|
| Where | A third **Convert** tab beside Buy and Sell in the coin page's trade panel | Coinbase puts Convert next to Buy/Sell; reuses the panel, review and receipt |
| Amount | Like Sell: coin quantity or USD value, the F2 slider and quick amounts; 100% converts the exact holding | Same controls people already know |
| Fee | **0.5%** of the amount converted, shown as its own line on the review and receipt | Real apps charge about 0.5% to 1%; a visible fee teaches what converting costs |
| Rate | Re-priced when you confirm, like buys and sells. The review says the rate may change slightly | No quote store; a locked 30-second quote (Binance) was considered and left out |
| Cost of the new coin | What the old coin was worth at conversion, plus the fee | Same as selling then buying; the old coin's gain or loss counts as realized (fits F10) |

**Design**
- Endpoints: `POST /trades/convert/preview` (the review) and `POST /trades/convert` with an
  Idempotency-Key. Body: `{ fromSymbol, toSymbol, quantity | amount }`, where `quantity` is coins of
  the From coin and `amount` is their USD value. `GET /trades/conversions/{id}` returns the receipt.
- One transaction: lock the user row, then **both holding rows in alphabetical order of symbol**,
  so two opposite conversions (SOL→BTC and BTC→SOL) can't deadlock. This keeps the "user row
  first" rule.
- Pricing, at one fresh price snapshot for both coins:
  1. Sell quantity of A: as given, or `amount ÷ price A` rounded down to 8 places.
  2. Proceeds `X` = sell quantity × price A, rounded down to the cent.
  3. Fee = 0.5% of `X`, rounded **up** to the cent, at least $0.01.
  4. Buy quantity of B = `(X − fee) ÷ price B`, rounded down to 8 places.
  5. Refuse (400) if `X − fee` is under $0.01.
- **V9:**
  - New `conversions` table: id, user_id, from/to symbols, both prices, the rate, fee,
    idempotency_key, request_hash, executed_at. `UNIQUE (user_id, idempotency_key)`.
  - `trades.conversion_id UUID NULL REFERENCES conversions`, and `trades.fee NUMERIC(18,2) NOT NULL
    DEFAULT 0`.
  - `trades.idempotency_key` and `request_hash` become nullable, with a check that a row has either
    its own key or a `conversion_id`. The plan's first idea (two trade rows sharing one key) breaks
    the existing `UNIQUE (user_id, idempotency_key)`, so the conversion holds the key and a retry
    replays both legs together.
- Records per conversion: one `conversions` row, two trade rows (SELL A with total `X`; BUY B with
  total `X` and fee), and two ledger entries (`TRADE_SELL +X`, `TRADE_BUY −X`). Cash doesn't change,
  the ledger stays append-only, and no ledger constraints change. B's average cost includes the fee.
  Portfolio, P&L and value history already work from trades and the ledger, so they need no change.
- Refusals: not enough of coin A (422), stale price for either coin (409), the same coin on both
  sides or too small (400), key reused with a different body (409). Audited as
  `CONVERSION_EXECUTED` / `CONVERSION_REJECTED`, like trades.
- UI: the Convert tab shows From (this coin, with "You own …"), a flip button, To (any of the 30
  coins), the amount controls, and "≈ 0.0123 BTC after the $0.25 fee". "Preview convert" opens a
  review with both legs, the rate (`1 SOL = 0.00213 BTC`), the fee and the practice-mode
  disclaimer; confirm shows a receipt with both legs. Recent trades show the pair as one row.
- Tests: opposite conversions at once (no deadlock, both correct), rollback when the buy leg fails,
  idempotency replay and key reuse, rounding and the fee minimum, stale price on either side.

**Honest trade-off:** users can already sell to cash and then buy, so this is a convenience
feature. It's the biggest and riskiest item, so it goes last.

---

## Other things worth adding

Ordered by value for the course and the demo:

1. **Login rate limiting / lockout (security gap).** There's no limit on failed logins today; only
   the email resend is rate limited. Throttle failed logins per email and per IP (for example 5 per
   15 minutes), audit them, and return 429. This fits T20 and should come before or with item 8.
2. **Full transaction history page.** The Portfolio page shows the latest 10 trades. A
   `/history` page with paging, a filter (buy, sell, deposit), deposits listed alongside trades,
   and a CSV export. `GET /trades` already pages.
3. **Realized P&L.** Only unrealized P&L is shown. Realized P&L per sell (from average cost) and a
   total on the Portfolio page would make the sells meaningful.
4. **Mobile layout of the coin page.** At 800 px the trade panel is cramped (seen during T18). Check
   it with T21.
5. **First-visit copy.** A new user sees "Welcome back". Say "Welcome" on the first visit.
6. **Frontend tests.** Vitest for the amount maths (items 3 and 6) and the API client's cold-start
   retry. This closes a known gap in the roadmap.

Not recommended for now: limit or stop orders (a matching engine), price alerts (needs a background
job and email), withdrawals back to the bank (adds Unit and Alpaca reversal flows), and the
watchlist (FR-09, planned for v2).

## Order

See "Build order (approved)" at the top.
