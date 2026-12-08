# Feedback round 2: ideas for later

**Status:** backlog. Written Dec 8, 2026, from Shahrez's review of the live site after T19. Nothing
here is scheduled yet. Pick items in a later round, confirm the details, and give each one an issue
and a branch, the same way as round 1 (`docs/plans/feedback-round-1.md`).

Each item says what to change, what is there today, and a rough size: **S** (an hour or two),
**M** (about half a day to a day), **L** (more than a day).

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

### R2-8. More ranges and zoom on Portfolio performance (M to L)

Today the chart shows one point per day for up to 30 days, with no range switch and no zoom.

- Add the same range switch as the price charts: 1D, 7D, 1M, 3M, and later 1Y and All.
- 7D, 1M and 3M: daily points from the existing `/portfolio/history` (raise the 30-day cap).
- 1D (hourly or finer): needs intraday prices. The backend can value holdings with the 24-hour
  series it already fetches for the Live chart (`/market/assets/{symbol}/series`). This is the L part.
- Reuse the zoom from the price chart (drag, buttons, reset).

### R2-9. Easier-to-read holdings table (S)

Make the coin names, tickers and headings larger, give the rows more height, and line up the
numbers (tabular figures). Consider a coin logo per row and a card layout on small screens.

## C. Settings

### R2-10. Light and dark theme (M)

The app is dark only. Add a Theme setting (Light, Dark, System) in Settings and the account menu,
using `next-themes` (shadcn's approach). The work is checking every page and chart color in light
mode, including chart colors that are hard-coded.

### R2-11. Show prices in CAD (M)

**Is it easy?** Fairly, if it is display only. Money stays in USD in the ledger, the trades and
the sandbox bank. Show CAD by converting at display time:

- Get the USD to CAD rate from CoinGecko (it can price in CAD, or use its exchange-rate data),
  cached like the other prices.
- Every amount goes through `formatMoney` in `lib/format.ts` (used in 14 files), so add a
  currency setting that it reads.
- Receipts and order reviews must still say the trade settles in USD, and show the rate used.
- Charts, quick amounts (+$10) and the deposit limit need care.

Making CAD the real account currency (a CAD ledger) is much bigger and is not recommended.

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

**A quick, simple version takes about 1 to 2 days.** That gives a chat box that answers questions
about coins and investing basics. It is not personalized advice.

- **AI service (about half a day):** the FastAPI stub already has `POST /v1/explain`. Make it call
  an LLM API with a fixed system prompt: educational only, no buy or sell recommendations, always
  ends with the not-financial-advice line (NFR-08). Add a 5-second timeout and a fallback answer.
  The API key goes in an environment variable on Render, never in the frontend.
- **Backend (about half a day):** `POST /api/v1/advisor/ask` in Spring Boot calls the AI service
  (the T17 contract). It needs a session and CSRF, a per-user rate limit, and an audit row per
  question (FR-11, NFR-09). It can pass the coin's current price so answers use live data.
- **Frontend (about half a day):** an AI Advisor page with a text box, the answers and the
  disclaimer, plus "Ask about BTC" from a coin page.
- **Tests:** a few backend tests with the AI service mocked; this also covers TC018, TC019,
  TC020 and TC027, which are "Not in v1" today.

A cheap, fast model is enough for this. Cost per question is small, but set a daily cap per user.
