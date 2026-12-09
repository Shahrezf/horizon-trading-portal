# T21 Usability review

Run on Dec 8, 2026 on the local stack (main at 7bd23f5), with a new account, in an 800 px wide
browser. Covers NFR-07 and TC030, plus the T21 notes from T18 and feedback round 1 (#48).

## 1. First-time user walkthrough

The goal: a brand-new user gets from the landing page to a first trade using only what is on the
screen. I acted as that user, reading every screen before acting and noting anything that would
make a beginner stop.

| Step | What happened | Time |
| --- | --- | --- |
| Landing page → Start practicing → Create account | Clear. Three fields, password rule shown | under 1 min |
| Check your email → open the link → Email verified | Clear. The email arrives at once (Mailpit locally) | under 1 min |
| Link bank | One button. The text named the providers ("Unit's sandbox bank", "Alpaca's sandbox", "brokerage wallet") and said "a few seconds", but the account took **about 90 s** on "Waiting for approval..." | 1.5 min |
| Fund wallet | Quick amounts make it one click. The hint "Up to $1,000,000.00 and no more than your bank balance" was confusing with $10,000 in the bank | under 1 min |
| Dashboard and guided tour | The tour (7 steps) explains practice mode, trading, portfolio and settings. The heading said **"Welcome back, Nora"** on the first visit, and step 1 showed a **Back** button with nothing to go back to | 1 min |
| Make a trade → Bitcoin → $100 → Review → Confirm → receipt | Clear. The review shows quantity, price, cash after and the disclaimer. At 800 px the trade panel was **cramped**: "Amount to spend (USD)" wrapped onto 3 lines. After the buy, the **sidebar still showed $1,000 cash and $0 in coins** (it only refreshed every 60 s) | 1 min |

**Result:** sign-up to first trade in about 4 to 5 minutes with no help needed, the bank-link wait
included. Nothing stopped the flow. Seven problems were found, and all are fixed in this change
(section 2).

**TC030 still needs a real first-time user.** The test case asks for someone who has never seen
Horizon. This walkthrough is a stand-in and does not count as that run. Section 4 is a short
script for that session.

## 2. Fixed in T21

| # | Problem | Fix |
| --- | --- | --- |
| 1 | "Welcome back" on the first visit (round-1 note) | The heading says "Welcome, Nora" until the tour has been seen, then "Welcome back". It is fixed for the visit, so finishing the tour does not change it on screen |
| 2 | Trade panel cramped at about 800 px (T18 note) | The coin page uses a fixed 20 rem trade column beside the chart (22 rem from `xl`) instead of thirds. The amount label row wraps instead of squeezing. Checked at 800 px, 1440 px and 375 px (no sideways scroll) |
| 3 | Sidebar, dashboard and portfolio figures stale after a trade | Every successful write (trade, conversion, deposit, watchlist, settings) now reloads the data on screen (`lib/api/data-changed.ts`, with Vitest). Previews and sign-in calls do not |
| 4 | Provider jargon on the link step | "Link your practice bank: Horizon opens a test bank account holding practice money and links it to your Horizon wallet." The providers stay named in the docs |
| 5 | "A few seconds" and "Waiting for approval..." while the account takes up to 2 min | "This can take a minute or two" and "Setting up..." |
| 6 | Confusing deposit limit hint | "Up to your bank balance, $10,000.00." (or "Up to $1,000,000.00 at once." when the bank holds more) |
| 7 | Tour step 1 had a Back button | Hidden on the first step only. Checked: hidden on step 1, shown on step 2, hidden again after going back |

## 3. Accessibility pass

These checks ran in the browser on the dashboard, Markets, a coin page, Portfolio and Settings:

- **Names and labels.** No unnamed buttons or links, no unlabelled form fields, and every image
  has alt text. The trade amount field is linked to its label.
- **Language.** `lang="en"` is set.
- **Keyboard.** Focus is visible on every control (outline ring). **New:** a "Skip to main
  content" link is the first Tab stop on every signed-in page. It shows when focused and moves
  focus to the page content, so keyboard users no longer tab through the sidebar on each page.
- **Tour.** Esc and the close button skip the tour, and the arrow keys move through it
  (driver.js).
- **Theme.** Light and dark both keep the practice-mode banner readable (checked in G8).

**Known minor issue (not fixed):** the sidebar's two small headings ("Your practice account",
"Market now", both `h2`) come before each page's `h1` in reading order. Screen readers still list
the `h1` first among the main landmarks. Left as is.

## 4. Script for the real TC030 session

Run this with someone who has never used Horizon, on https://horizon.shahrez.com.

1. Give them only this: "Create an account, add practice money, and buy some Bitcoin. Think out
   loud. I won't help unless you're stuck for a minute."
2. Note the time at the start, each step where they pause for more than 10 s, anything they ask,
   and the time of the receipt.
3. **Pass:** they reach a trade receipt without help.
4. Afterwards, ask:
   - "What does practice mode mean here?" (checks NFR-08)
   - "What was confusing?"
5. Record the result in `docs/testing/test-report.md` (TC030 row), and open an issue for each
   problem found.
