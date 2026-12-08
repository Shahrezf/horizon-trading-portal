# Feedback round 2: plan and backlog

**Status:** build order approved by Shahrez on Dec 8 (below). Written Dec 8, 2026, from his review
of the live site after T19. Each row gets a branch and a PR, the same way as round 1
(`docs/plans/feedback-round-1.md`).

Each backlog item says what to change, what is there today, and a rough size: **S** (an hour or
two), **M** (about half a day to a day), **L** (more than a day).

## Build order (approved Dec 8)

The backlog items (R2-n) below become steps G1 to G10 in 9 PRs. Work top to bottom, one PR per
row: a `feature/G<n>-...` branch, one Conventional Commit per step with its requirement IDs, and
the CI checks in CLAUDE.md for every area it touches. Merge only when Shahrez says so, after CI is
green (squash, delete the branch), then sync `main` before the next row.

Cheap, frontend-only wording and layout fixes go first, then the chart work, then the settings
that touch every page (theme, CAD), and the tour last.

| PR | Step | Backlog | Change | Size | Requirements | Area | Schema / API | Tests |
|---|---|---|---|---|---|---|---|---|
| 1 | G1 | R2-13, R2-14, R2-15, R2-3 | Landing page and sign-in panel brought up to date; course credit and backend status line removed; favicon | M | NFR-07, NFR-08 | `app/page.tsx`, `app/(auth)/layout.tsx`, `components/system-status.tsx` (deleted), `app/icon.svg`, `app/apple-icon.png` | none | lint, prettier, tsc, Vitest, build; browser check of `/`, `/login` and the tab icon |
| 2 | G2 | R2-6, R2-7, R2-2 | "Coin value" label; new price-freshness indicator; "Make a trade"; Markets rows look clickable with a hint line | S | FR-04, FR-05, NFR-07, TC026 | `dashboard-view.tsx`, `portfolio-cards.tsx`, `market/freshness-badge.tsx`, `markets/` | none | Vitest for the fresh/stale state of the indicator; browser check |
| 3 | G3 | R2-4, R2-16 | Account menu that looks like a menu (avatar, name, email, chevron, Settings and Log out with icons); sidebar summary (cash, coin value, BTC/ETH, last update) | M | FR-01, FR-04, FR-05, NFR-07, NFR-08 | `user-menu.tsx`, `app-nav.tsx`, `app-shell.tsx` | none (reuses `/portfolio` and `/market` data) | Vitest if the summary has logic; browser check desktop and mobile |
| 4 | G4 | R2-12 | "Hide IP addresses" switch on the admin audit table, on by default, kept in the browser | S | FR-12, NFR-09, TC021 | `app/(app)/admin/` | none | Vitest for the default; browser check as an admin |
| 5 | G5 + G6 | R2-5, R2-8 | Zoom anchored at the newest price and following new points; Portfolio performance 7D/1M/3M with the same zoom | M | FR-04, FR-05, TC010, TC036 | `lib/chart-zoom.ts`, `market/price-chart.tsx`, `market/range-switcher.tsx`, `portfolio/performance-chart.tsx`, `portfolio/PortfolioService` (`HISTORY_DAYS` 30 → 90) | OpenAPI: `/portfolio/history` description says 90 days; `gen:api` | Vitest "zoom anchored at the end"; `PortfolioIntegrationTest.historyCoversAtMostThirtyDays` → 90; `./mvnw verify` |
| 6 | G7 | R2-9 | Easier-to-read holdings table (larger text, taller rows, tabular figures, coin icons, cards on small screens) | S | FR-04, NFR-07 | `portfolio/holdings-table.tsx` | none | browser check desktop and mobile |
| 7 | G8 | R2-10 | Light, Dark and System theme in Settings and the account menu | M | NFR-07, NFR-08 | `app/layout.tsx`, `globals.css`, every chart color, Settings page | none; new dependency `next-themes` (pinned, advisories checked) | browser check of every page in both themes; the disclaimer banner stays readable |
| 8 | G9 | R2-11 | Show amounts in CAD everywhere USD is shown today; money stays USD underneath | M–L | FR-03, FR-04, FR-05, FR-06, FR-07, FR-08, NFR-08 | `lib/format.ts` (15 files use `formatMoney`), Settings, trade and deposit forms, market package for the USD→CAD rate | **V11** `users.display_currency` (USD or CAD); OpenAPI: the setting on `/auth/me` and the settings endpoint, the cached rate; `gen:api` | backend tests for the setting and the cached rate; Vitest for formatting; receipts show the rate and "settles in USD" |
| 9 | G10 | R2-1 | Guided tour on first sign-in, skippable, restartable from Settings | L | NFR-07, TC030 (with T21) | new tour component, Settings, `auth` (the "tour seen" flag on `/auth/me`) | **V12** `users.tour_seen_at`; OpenAPI: `/auth/me` field + an endpoint to mark it seen; `gen:api`; a tour library if it gives the better result (pinned, advisories checked) | integration test for the flag (session only, CSRF); Vitest for step logic; keyboard and mobile check |

**Decided Dec 8**

- **G9 (CAD):** the choice is saved on the account (V11), so it follows the user to any device.
  With CAD on, every amount that shows USD today shows CAD instead: balances, prices, P&L, charts
  and their axes, quick amounts, the deposit limit, reviews and receipts. The ledger, trades and
  the sandbox bank stay in USD (wallet design unchanged). Plan for typed amounts: the user types
  CAD and the backend converts to USD with `BigDecimal` at the cached rate, which the review shows;
  the receipt says the trade settled in USD and shows the rate. Typed CAD was confirmed by
  Shahrez on Dec 8. It adds an optional `currency` field to the trade, conversion and deposit
  requests and an `fxRate` to their replies. A stale or sample rate refuses CAD amounts
  (409 `FX_RATE_STALE`). Onboarding stays in USD: it comes before Settings can be opened.
- **G10 (tour):** use whichever option gives users the best result; a new package is fine.
  Built with driver.js 1.14.0 (MIT, no dependencies, keyboard support, the popover is a
  dialog). The tour runs on the dashboard and points at the app shell, so it never changes
  page, and steps whose target is hidden on a phone are dropped or point at the menu button.
  Finishing or skipping it is saved on the account (V12 `users.tour_seen_at`,
  `POST /auth/me/tour`). Settings has "Restart the tour".
- **Later, not in this round:** the AI advisor (R2-18, its own plan and build later) and the
  R2-17 ideas. If picked later, a *practice reset* and *limit/stop orders* change the wallet/money
  design (append-only ledger, trades fill at live prices in `TradeService`), so they need a design
  agreed first.

**Rules that matter here**

- G2 and G3 both edit the dashboard and shell, and G5 + G6 and G7 both edit the Portfolio page,
  so keep to the order and don't run rows in parallel.
- G8 (theme) touches every page, so it goes after the layout changes in G1 to G7.
- Migrations: the next free number on `main` is **V11** (G9), then **V12** (G10). If the order
  changes, take the next free number. Never edit a migration that is on `main`.
- After the round: T20, T21 (TC030, using the tour from G10), T17, T22.

## A. First-time experience and navigation

### R2-1. Guided tour on first sign-in (L)

When a user signs in for the first time (after onboarding), offer a short tour they can skip.
Like the product tours in many apps, it points at each part of the screen in turn:

- The sidebar tabs: Dashboard (your overview), Markets (all 30 coins), Portfolio (holdings, profit
  and loss, history), AI Advisor (coming in v2), and where Settings and Log out are.
- How to place a trade: open a coin from Markets, then use the Buy, Sell or Convert panel, review
  the order, confirm, and read the receipt.
- Key terms in one line each: market cap, 24h change, average cost, unrealized P&L, allocation,
  the 0.5% conversion fee.
- How the app works: prices come from CoinGecko and refresh every 2 minutes; all money is
  simulated ($10,000 practice balance from a sandbox bank); nothing is financial advice.

Details to decide:

- Show it once, store "tour seen" on the user (a column or a small `user_preferences` table, new
  migration), and add "Restart the tour" to Settings or the account menu.
- "Skip tour" on every step. Steps work with the keyboard and on mobile.
- Build it with a small library (for example a driver.js-style overlay) or a few shadcn Popovers.
  Check advisories and pin the version if a library is added.
- Fits T21 (usability) and TC030: test it with a first-time user.

### R2-2. Say that coins on the Markets page can be clicked (S)

Add one line under "All coins", such as "Select a coin to see its chart and trade it", and make
the rows look clickable (hover state, a chevron at the end of the row).

### R2-3. A custom favicon (S)

There is no favicon today (no `app/icon.*` or `favicon.ico`). Add `frontend/src/app/icon.svg`
(the Horizon mark) and `apple-icon.png`; Next.js picks them up by file name.

### R2-4. Settings in the account menu, and a clearer Log out (S)

Settings is already in the account menu at the bottom of the sidebar, but it is easy to miss that
your name is a button. Make the account button look like a menu (avatar, name, email, a chevron),
and show "Settings" and "Log out" with icons. Shahrez also asked for Settings on the right-hand
side: one option is an avatar menu in a top-right header with the same two items.

### R2-16. Use the empty space in the sidebar (M)

The sidebar is mostly empty below the four links. Ideas, pick one or two:

- A small "Your cash" and "Portfolio value" summary.
- A "Market now" box: BTC and ETH prices with their 24h change, or a mini market-breadth bar.
- A "Tip of the day" card (one term or trading idea), linked to the tour (R2-1).
- The practice-mode note and the last price update time.

## B. Dashboard, charts and holdings

### R2-5. Zoom in towards the latest price (S)

Today the + button zooms around the middle of the chart. It should zoom towards the right-hand
edge, so the newest prices (the current minute on the Live range) stay in view, and the view
should follow new points as prices refresh. The math lives in `lib/chart-zoom.ts`
(`zoomAround`), so add a Vitest case for "zoom anchored at the end".

### R2-6. Rename "Holdings value" to "Coin value" (S)

On the dashboard card, "Coin value" (or "Value of your coins") is clearer next to "Cash balance".
Use the same word on the Portfolio page.

### R2-7. Replace the pulsing "Live" dot, and rename "Browse markets" (S)

The slow glowing green dot (`components/market/freshness-badge.tsx`) feels generic. Options:

- Plain text: "Updated 12:05 AM" with a small refresh icon that turns once when prices refresh.
- A thin progress ring that counts down to the next refresh (every 2 minutes).
- A solid status chip: "Prices live" in green, "Prices delayed" in amber when stale.

Change the "Browse markets" button to "Make a trade" (it still goes to Markets).

### R2-8. 7D, 1M and 3M ranges and zoom on Portfolio performance (M)

**Decided Dec 8:** daily ranges only, with no 1D or Live view. Today the chart shows one point per
day for up to 30 days, with no range switch and no zoom.

- Add a range switch with 7D, 1M and 3M, the same control as the price charts but without Live
  or 1D.
- All three use the daily points from the existing `/portfolio/history`. Raise its 30-day cap to
  90 days and update `PortfolioIntegrationTest.historyCoversAtMostThirtyDays`.
- Reuse the zoom from the price chart: drag, buttons and reset.

### R2-9. Easier-to-read holdings table (S)

Make the coin names, tickers and headings larger, give the rows more height, and line up the
numbers (tabular figures). Consider a coin logo per row and a card layout on small screens.

## C. Settings

### R2-10. Light and dark theme (M)

The app is dark only. Add a Theme setting (Light, Dark, System) in Settings and the account menu,
using `next-themes` (shadcn's approach). The work is checking every page and chart color in light
mode, including chart colors that are hard-coded.

### R2-11. Show prices in CAD, for display only (M)

**Decided Dec 8:** CAD is a display setting only. Money stays in USD in the ledger, the trades and
the sandbox bank, and amounts are converted when they are shown.

- Get the USD to CAD rate from CoinGecko (it can price in CAD, or use its exchange-rate data),
  and cache it like the other prices.
- Almost every amount goes through `formatMoney` in `lib/format.ts` (used in 14 files). Add a
  currency setting (USD or CAD) that it reads, saved on the user or in the browser.
- Order reviews and receipts still say the trade settles in USD, and they show the rate used.
- Typed amounts, quick amounts (+$10), the deposit limit and chart axes stay in USD, or say
  "USD" plainly. Decide which when building.

## D. Admin

### R2-12. Blur the IP column in the admin audit view (S)

For demos, add a "Hide IP addresses" switch above the audit table that blurs the whole IP column
(CSS blur), on by default. Store the choice in the browser only. The data is still returned to an
admin, so this is for screen sharing, not security.

## E. Landing page and sign-in page

### R2-13, R2-14, R2-15. Bring the landing page up to date (M)

- Feature cards still mark the practice wallet and simulated trading as "Coming soon"; they are
  live. Update the features to what exists now: 30 coins, live charts with zoom, buy, sell and
  convert, portfolio and P&L, watchlist, account security (rate limit, password reset).
- Fix the coin count and any other numbers that are out of date.
- Make "How it works" larger and easier to read: bigger step numbers, shorter text, more space.
- Remove "INFO 4290 · Team 6" from the landing page footer and the sign-in side panel
  (`app/(auth)/layout.tsx`), and remove the backend status line (`components/system-status.tsx`)
  wherever it shows. The AI learning assistant card can keep "Coming soon" (v2).
  Keep the course credit in the README and the report instead.
- Keep the "Sample data" label on the landing page preview.

## F. Missing features and improvements (Claude's suggestions, R2-17)

For Shahrez to pick from; none of these are agreed.

**Users**

- Transaction history with filters and CSV export (#113) and realized P&L (#114), already in the
  backlog.
- Price alerts ("tell me when BTC passes $50,000"), by email or in the app.
- Limit and stop orders, filled by the backend when the price is reached. Good for learning.
- A short "Learn" section: what a coin is, fees, risk, diversification, linked from the tour.
- A practice reset: start over with a fresh $10,000.
- Mobile layout check on every page (the trade panel and tables especially).

**Technical**

- End-to-end browser tests (Playwright) for register, onboarding, trade and convert, run in CI.
  T19 had to do these by hand.
- Error monitoring (for example Sentry) on the frontend and backend.
- Render's free tier sleeps: a paid instance or a scheduled ping would remove the 2-minute cold
  start and keep the deposit settler running.
- Rate limits on the other write endpoints (trades, watchlist), not only login and password reset.
- Database backups and a restore test on Neon.
- An accessibility pass (contrast, keyboard, screen reader labels), part of T21.
- Clear the Dependabot PRs (#120, #91, #11).

**Usage**

- Privacy-friendly analytics (page views and where new users drop out of onboarding).
- A "Send feedback" link in the account menu.

**Business**

- Classrooms: a teacher creates a group, students join with a code, and the teacher sees
  progress. The clearest fit for a learning product.
- Trading challenges and a leaderboard (best return in a month), with practice money only.
- Partnerships with schools or exchanges' education programs. Horizon never handles real money.

## G. AI advisor estimate (R2-18)

### Option 1: the most basic version, a direct call to Gemini (about half a day to 1 day)

A plain Q&A box: the user asks a general question about coins or investing and gets one answer.
There is no chat memory and no personal advice.

- **Backend (about 2 to 3 hours):** a new `advisor` package with
  `POST /api/v1/advisor/ask {question}`. It calls the Gemini API over HTTP using Spring's
  `RestClient`, with a fixed system prompt. The prompt says to explain only, never tell the user to
  buy or sell, and keep answers short. The backend:
  - Adds the not-financial-advice line to every answer (NFR-08).
  - Caps questions at about 500 characters.
  - Uses a 5-second timeout, then returns "The advisor is unavailable right now".
  - Allows about 20 questions per user per day.
  - Writes an `ADVISOR_QUESTION` audit row (FR-11) with the user and the question length, not
    the text.

  The key goes in `GEMINI_API_KEY` on Render and in `.env.example` as a placeholder. Never send
  the user's name, email or balances to Gemini.
- **Frontend (about 2 hours):** the AI Advisor page (today a "v2" placeholder) gets a text box,
  the answer, the disclaimer, and three example questions to click.
- **Tests (about 1 hour):** backend tests with the Gemini call mocked: an answer, a timeout, the
  daily limit, and the session and CSRF checks. These let TC018, TC019, TC020 and TC027 run
  instead of being "Not in v1".
- **Contract:** add the endpoint to `docs/openapi.yaml` and run `npm run gen:api`.

This skips the FastAPI service. `ai-service` is not deployed yet (`AI_SERVICE_URL` is "later" in
`docs/setup/deployment.md`), so calling Gemini from Spring Boot avoids a second Render service.
The trade-off: T17 (the Spring Boot to FastAPI contract) stays a stub. Moving the call into
`ai-service` later is a small change behind the same endpoint.

Before building, check Gemini's current free-tier limits and data terms. Free tiers may use
prompts to improve the model, which is another reason to send only the question.

### Option 2: through the FastAPI service (about 1 to 2 days)

The same feature, but `ai-service` calls Gemini and Spring Boot calls `ai-service` (T17). It
needs a second service deployed on Render, so it takes longer to set up.
