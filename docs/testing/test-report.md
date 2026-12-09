# Horizon test report (T19, #46)

**Status:** run on Dec 7, 2026, and brought up to date on Dec 8 (T22): TC030 passed with real
first-time users, and defect D1 is fixed. All 43 cases have a result (section 1), the
traceability table is updated (section 2), and the one minor defect is fixed (section 4). Later
passes: security and concurrency in [`security-review.md`](security-review.md) (T20) and
usability in [`usability-review.md`](usability-review.md) (T21). Plan:
[`docs/plans/t19-test-cases.md`](../plans/t19-test-cases.md).

TC001 to TC031 come from the INFO 4190 Final Report, sections 4.2 and 4.3. TC032 onward are new:
they cover features added after that report (feedback round 1, F1 to F8) and the watchlist and
admin features (FR-09, FR-12) built in INFO 4290.

## 1. Results

Run on Dec 7, 2026, on `feature/T19-test-cases` (main at 09aa15e plus the T19 docs).

**Automated runs:**

- Backend, `cd backend && ./mvnw verify` (unit tests plus Testcontainers Postgres): **213 tests
  in 27 classes, 0 failures, 0 errors, 0 skipped.**
- Frontend, `cd frontend && npm test` (Vitest): **38 tests in 4 files, all passed**
  (`amounts.test.ts`, `chart-zoom.test.ts`, `conversion.test.ts`, `trade-history.test.ts`).

**Manual runs:** in the browser against the local stack (`docker compose`, `MAIL_PROVIDER=smtp`,
frontend on `next dev` at :3000). Dashboard, trade, watchlist and position cases used the local
demo account. Onboarding and account cases used a fresh local test account at an
`example.test` address, with the email links taken from Mailpit. The audit rows were checked in
the local `audit_log` table. Screenshots are in [`evidence/`](evidence/), taken from the test
account at 60% size.

**Plaid became Unit + Alpaca.** TC007 ("Select Plaid Sandbox test bank") and TC031 ("Plaid token
confinement") were run against the Unit sandbox link that replaced Plaid.

"Where": **Auto** = automated test only; **Local** = automated test plus a manual check on the
local stack; **Live** = also checked on https://horizon.shahrez.com.

| TC | Scenario | How it was run | Where | Result | Date | Evidence |
|---|---|---|---|---|---|---|
| TC001 | Invalid login (password empty) | `AuthIntegrationTest.registerWithBlankPasswordShowsPasswordIsRequired`. Manual: log in with an email and no password; the form shows "Password is required." | Local | Pass | Dec 7 | Test |
| TC002 | Successful login | `AuthIntegrationTest.loginSetsHttpOnlyCookies`, `registerSignsInAndMeReturnsTheUser`. Manual: after sign-in, `document.cookie` shows only `XSRF-TOKEN` (`hz_access` and `hz_refresh` are HttpOnly), and localStorage and sessionStorage are empty, locally and on live | Live | Pass | Dec 7 | Test |
| TC003 | Missing or tampered session | `AuthIntegrationTest.meWithoutOrWithTamperedCookieIsUnauthenticated`, `expiredAccessTokenIsRejected`; `SecurityBaselineTest.protectedRouteWithoutSessionReturns401`. Manual: /dashboard while signed out goes to `/login?next=%2Fdashboard` | Local | Pass | Dec 7 | Test |
| TC004 | CSRF missing on a state change | `AuthIntegrationTest.stateChangeWithoutCsrfIsRejectedAndAudited`, `signedInStateChangeWithoutCsrfIsRejected`; `SecurityBaselineTest.stateChangeWithoutCsrfIsRejected`; `ProblemDetailAccessDeniedHandlerTest` (every 403 leaves an audit row) | Auto | Pass | Dec 7 | Test |
| TC005 | Refresh-token reuse | `AuthIntegrationTest.reusingARotatedRefreshTokenRevokesTheWholeFamily`, `refreshRotatesTheTokenInTheSameFamily` | Auto | Pass | Dec 7 | Test |
| TC006 | Logout revocation | `AuthIntegrationTest.logoutClearsCookiesAndRevokesTheSession`, `logoutWhenAlreadySignedOutIsHarmless`. Manual: Log out from the account menu, then /dashboard goes back to the login page | Local | Pass | Dec 7 | Test |
| TC007 | Link a sandbox bank (Unit, was Plaid) | `BankingIntegrationTest.linkOpensBothAccountsAndNeverShowsTheFullNumber`, `linkingTwiceOpensNothingNew`, `aLinkDoesNotWaitForAchApproval`. Manual: fresh account, Connect bank; "Unit Sandbox Bank Checking ••0886" with $10,000.00 available | Local | Pass | Dec 7 | Test |
| TC008 | Fund the wallet with 10,000 | `BankingIntegrationTest.fundingMovesMoneyOnceAndAReplayReturnsTheSameDeposit`, `cashIsTheSumOfCreditedDeposits`, `theAchTransferSettlesInTheBackground`. Manual: Add funds $10,000; "Your practice wallet holds $10,000.00"; `DEPOSIT_COMPLETED` audited | Local | Pass | Dec 7 | Test |
| TC009 | Invalid funding amount (−500) | `BankingIntegrationTest.aBadAmountIsRefused` (parameterized), `moreThanTheBankBalanceIsRefused`. Manual: −500 is refused in the form and the balance is unchanged, but the message is wrong (see defect D1) | Local | Pass, minor defect [#126](https://github.com/Shahrezf/horizon-trading-portal/issues/126) (fixed in #128) | Dec 7 | Test, #126 |
| TC010 | Dashboard loads | `PortfolioIntegrationTest.holdingsAreValuedAtCurrentPricesWithProfitAndLoss`, `aNewUserHasAnEmptyPortfolio`, `anotherUsersCoinsNeverShowUp`, `historyReplaysCashAndCoinsDayByDay`. Manual (demo account): portfolio value, cash, holdings value, BTC/ETH/SOL chart, top movers, 30-day performance, allocation, Watchlist card and holdings table | Local | Pass | Dec 7 | [TC010.png](evidence/TC010.png) |
| TC011 | Market data loads (BTC page) | `MarketControllerTest.listReturnsQuotesWithDecimalStringsAndFreshness`, `marketDataNeedsASession`; `MarketServiceTest.candlesUseUnixSecondsAndAreCachedPerCoinAndRange`, `seriesUsesUnixSecondsAndIsCachedPerCoin`. Manual: BTC page shows price, 24h change, Live/1D/7D/1M/3M chart, position card and the Buy/Sell/Convert panel | Local | Pass | Dec 7 | [TC011.png](evidence/TC011.png) |
| TC012 | CoinGecko 429 fallback | `CoinGeckoClientTest.rateLimitBecomesCoinGeckoException`; `MarketServiceTest.failedRefreshServesTheLastGoodPricesFromCache`, `withNothingCachedAFailureServesStaleMockDataForEveryCoin`, `afterAFailureCoinGeckoIsNotCalledAgainUntilTheBackoffPasses`, `seriesFallsBackToStaleMockDataWhenCoinGeckoIsDown`. The manual WireMock 429 run was not needed: the tests drive the same 429 path | Auto | Pass | Dec 7 | Test |
| TC013 | Buy order review | `TradeIntegrationTest.previewShowsTheTradeWithoutSavingIt`. Manual: a $10 BTC buy opens "Review buy order" with quantity, price, total, cash after and the disclaimer; nothing is placed until Confirm | Live | Pass | Dec 7 | Test |
| TC014 | Successful buy | `TradeIntegrationTest.buyFillsAtTheServerPriceAndMovesCashAndCoins`, `buyByAmountRoundsTheQuantityDown`. Manual: Confirm buy opens the receipt; cash $468.56 → $458.56 and BTC +0.00021041; `TRADE_EXECUTED` audited. Live: an existing receipt checked | Live | Pass | Dec 7 | [TC014.png](evidence/TC014.png) |
| TC015 | Buy more than the cash balance | `TradeIntegrationTest.buyingMoreThanTheCashIsRefusedAndNothingIsRecorded`, `sellingMoreThanIsHeldIsRefused`. Manual: $1,000 with $468.56 cash shows "You don't have enough practice cash for this order." and no trade is placed | Local | Pass | Dec 7 | Test |
| TC016 | Successful sell | `TradeIntegrationTest.sellCreditsCashAndClosesThePosition`. Manual: sell 0.0002 BTC; the receipt shows $9.50 received, cash $458.56 → $468.06 | Local | Pass | Dec 7 | Test |
| TC017 | Add to watchlist | `WatchlistIntegrationTest.anAddedCoinIsSavedAndShowsOnTheDashboard`. Manual: Watch on the BTC page turns into "Watching" and BTC shows on the dashboard Watchlist card | Local | Pass | Dec 7 | Test |
| TC018 | AI advisor query | Not run: the AI advisor (FR-10) is v2. The sidebar shows "AI Advisor" marked v2, with no page | n/a | Not in v1 | Dec 7 | n/a |
| TC019 | AI advisor logging | Not run: FR-11 is v2 | n/a | Not in v1 | Dec 7 | n/a |
| TC020 | LLM fallback branch | Not run: FR-10 and FR-11 are v2 | n/a | Not in v1 | Dec 7 | n/a |
| TC021 | Admin audit view | `AdminIntegrationTest.anAdminSeesSecurityEventsNewestFirst`, `pagingAndFiltersAreChecked`. The local stack has no account in `ADMIN_EMAILS`, so the manual check is the live one (see the live notes below) | Auto | Pass | Dec 7 | Test |
| TC022 | Disclaimer visibility | Manual: the practice-mode banner is on every page checked (auth pages, onboarding, dashboard, markets, coin page, settings, admin), and the disclaimer is in the buy review, the buy and sell receipts, and the conversion review and receipt | Local | Pass | Dec 7 | [TC010.png](evidence/TC010.png), [TC014.png](evidence/TC014.png), [TC038.png](evidence/TC038.png) |
| TC023 | Performance (about 2 s) | Manual: Navigation and Resource Timing in the browser, on `next dev` (not a production build). Dashboard, warm: first paint 0.47 s, all API data in by 0.44 s. BTC page: first paint 0.49 s, all data by 1.09 s. Markets, first visit (includes the dev server compiling the page): first paint 2.35 s, data by 1.70 s. The first dashboard load after the backend restarted, while `./mvnw verify` was running, took 2.65 s for `/portfolio/history`. Live (production): dashboard data by 1.16 s, BTC page data by 1.11 s | Live | Pass (warm pages well under 2 s; see note) | Dec 7 | Timings in this row |
| TC024 | Concurrent buy and sell | `TradeIntegrationTest.concurrentBuysNeverSpendMoreThanTheCash` (12 × $3,000 against $10,000: exactly 3 fill), `concurrentSellsNeverSellMoreThanIsHeld` | Auto | Pass | Dec 7 | Test |
| TC025 | Duplicate submit, one Idempotency-Key | `TradeIntegrationTest.replayingAKeyReturnsTheOriginalReceiptWithoutASecondTrade`, `theSameKeySentTwiceAtOnceTradesOnce`, `reusingAKeyForADifferentOrderIsAConflict`; `ConversionIntegrationTest.replayingAKeyReturnsTheOriginalReceiptWithoutConvertingTwice` | Auto | Pass | Dec 7 | Test |
| TC026 | Stale market price | `MarketServiceTest.cachedPricesBecomeStaleAfterStaleAfter`, `withNothingCachedTheSavedSnapshotIsServedBeforeMockData`, `anOldSnapshotIsStaleSoTradingStaysPaused`, `tradeQuoteFromMockDataIsStale`; `PriceSnapshotStoreIntegrationTest`; `TradeIntegrationTest.stalePricesPauseTrading` | Auto | Pass | Dec 7 | Test |
| TC027 | AI advisor timeout | Not run: needs the backend-to-FastAPI call from T17, which was dropped for v1 (Dec 8); the advisor is v2 | n/a | Not in v1 | Dec 7 | n/a |
| TC028 | Unauthorized admin access | `AdminIntegrationTest.aTraderIsRefusedAndTheAttemptIsAudited`. Manual: the demo account (a trader) opens /admin and sees "You don't have access to this page"; `FORBIDDEN` rows for `/api/v1/admin/audit` and `/api/v1/admin/demo` are in `audit_log`. Same refusal on live | Live | Pass | Dec 7 | [TC028.png](evidence/TC028.png) |
| TC029 | Rollback on a database failure | `TradeIntegrationTest.aFailureMidTradeRollsEverythingBack`; `ConversionIntegrationTest.aFailureOnTheBuyLegRollsEverythingBack` | Auto | Pass | Dec 7 | Test |
| TC030 | Beginner onboarding usability | Several real first-time users went through the app from sign-up on their own, without help (reported by Shahrez, Dec 8). Before that, T21's walkthrough fixed 7 rough edges: `docs/testing/usability-review.md` | n/a | Pass | Dec 8 | T21 |
| TC031 | Bank token confinement (Unit, was Plaid) | `BankingIntegrationTest.linkOpensBothAccountsAndNeverShowsTheFullNumber`, `anAlpacaFailureReturns502AndARetryResumesWithoutReopeningUnit`, `aUnitFailureReturns502BankProviderError`, `anotherUsersAccountIsNotFound`. Manual: after linking, browser storage is empty, only `XSRF-TOKEN` is readable, and `GET /bank/accounts` returns Horizon's own id, the bank name and the last 4 digits; no Unit or Alpaca id or token | Local | Pass | Dec 7 | Test |
| TC032 | Login rate limit (F3) | `LoginRateLimitIntegrationTest` (5 tests, see section 3). Manual (test account, through the API): five failed sign-ins, then the right password gets 429 `RATE_LIMITED` "Too many failed sign-in attempts. Try again in 15 minutes."; `LOGIN_FAILED` and `LOGIN_RATE_LIMITED` audited; once the failures were 15 minutes old, sign-in worked again | Local | Pass | Dec 7 | Test |
| TC033 | Forgot password (F4) | `PasswordResetIntegrationTest` (6 tests). Manual (through the API and Mailpit): a known and an unknown email both get 202, and only the known one receives an email; the link resets the password (204); using it again is refused (400); every refresh session of the account is revoked (0 of 3 left live); the new password signs in. Further reset requests within the window get 429 | Local | Pass | Dec 7 | Test |
| TC034 | Account settings (F5) | `AccountSettingsIntegrationTest` (5 tests). Manual: renaming shows the new name in the account menu at once (`PROFILE_UPDATED`); a wrong current password is a field error, "Your current password is incorrect.", audited as `PASSWORD_CHANGE_FAILED` | Local | Pass | Dec 7 | Test |
| TC035 | 30 coins with sorting (F6) | `TrackedAssetTest.listsThirtyCoinsWithUniqueTickersAndCoinGeckoIds`, `stablecoinsAreNotListed`; `MarketControllerTest.listReturnsQuotesWithDecimalStringsAndFreshness`. Manual: 30 rows with price, 24h change and market cap ($957.1B for BTC); price sorts both ways, and 24h, coin name and market cap sort; searching "sol" leaves only SOL | Local | Pass | Dec 7 | [TC035.png](evidence/TC035.png) |
| TC036 | Live chart and zoom (F7) | `chart-zoom.test.ts`. Manual: the Live range shows the last 24 hours; Zoom in narrows the chart (its label becomes "zoomed in, from $455.62 to $450.87") and Reset zoom returns to the full range. A new point arriving on refresh was not watched by hand | Local | Pass | Dec 7 | Test |
| TC037 | Amount slider and quick amounts (F2) | `amounts.test.ts`. Manual: with $468.56 cash, +$1,000 is disabled; on Sell, 100% fills exactly 0.04386859 BTC, the whole holding | Local | Pass | Dec 7 | Test |
| TC038 | Coin-to-coin conversion (F8) | `ConversionIntegrationTest.convertSellsOneCoinAndBuysAnotherWithTheFeeAndCashUnchanged`, `ConversionPricingTest`, `conversion.test.ts`. Manual: 1 SOL to ETH; the review shows the 0.50% fee (−$0.30) and 0.04107651 ETH to receive; the receipt shows both legs; cash is $468.06 before and after; `CONVERSION_EXECUTED` audited | Local | Pass | Dec 7 | [TC038.png](evidence/TC038.png) |
| TC039 | Conversion beyond the holding (F8) | `ConversionIntegrationTest.convertingMoreThanIsHeldIsRefusedAndAudited`. Manual: 100 SOL with 18.32 held shows "You don't hold enough SOL for this conversion." | Local | Pass | Dec 7 | Test |
| TC040 | Position card on the coin page (F1) | Manual: BTC (held) shows $2,074.86, 0.04365818 BTC, average cost $68,953.28, 27.3% of the portfolio and −$935.51, the same as the dashboard holdings row; BNB (not held) shows "You don't own any BNB yet" with $468.06 cash to buy with | Local | Pass | Dec 7 | [TC011.png](evidence/TC011.png) |
| TC041 | Remove from the watchlist (FR-09) | `WatchlistIntegrationTest.addingTwiceKeepsOneRowAndRemovingTakesItOff`, `aCoinHorizonDoesNotListIsRefused`, `eachUserSeesOnlyTheirOwnWatchlist`, `changesNeedASessionAndACsrfToken`. Manual: "Remove BTC from watchlist" on the dashboard card takes BTC off; ETH stays | Local | Pass | Dec 7 | Test |
| TC042 | Admin demo reset (FR-12) | `AdminIntegrationTest.theDemoResetRebuildsOnlyTheDemoAccountAndIsAudited`. Not pressed by hand: no local admin account, and on live it would sign out anyone using the demo | Auto | Pass | Dec 7 | Test |
| TC043 | Admin role from `ADMIN_EMAILS` (FR-12) | `AdminIntegrationTest.adminEmailsIsTheWholeList` and the grant in `setUp`. The restart with and without the variable was not done by hand | Auto | Pass | Dec 7 | Test |

**Summary:** 43 cases. 39 Pass (TC009's minor defect #126 is fixed), 4 Not in v1 (TC018, TC019,
TC020, TC027: AI advisor, v2). No failures.

**Latest automated runs (Dec 8, main after T21):** backend `./mvnw verify` **321 tests, 0
failures** (T20 added the endpoint security matrix and five concurrency tests); frontend Vitest
**75 tests, all passed**.

**TC023 note:** the 2 s target is met for warm pages locally. The numbers come from the dev
server, which compiles a page the first time it is opened and runs each data request twice
(React Strict Mode), so a production build is faster. The one slow call seen,
`/portfolio/history` at 2.65 s, was on a cold cache while the backend test suite was using the
machine; on the next load it took 40 ms. On the live site, Render's free tier sleeps when idle,
so the first request after a sleep can take much longer; that is a hosting limit, not the app.

### Live site checks (https://horizon.shahrez.com)

Checked read-only in the browser on Dec 7 at about 11:30 PM, after Shahrez signed in to his live
test account (a trader). Claude does not enter passwords or place trades on the live site.

- **TC002 (Pass, live):** signed in, `document.cookie` shows only `XSRF-TOKEN` (so `hz_access`
  and `hz_refresh` are HttpOnly), and localStorage and sessionStorage are empty.
- **TC013, TC014 (Pass, live):** no new order was placed during the check. The receipt of a $800
  BTC buy that the same account placed earlier on Dec 7 opens at `/trades/{id}` with the
  quantity, price, total, $0.00 fees, cash after and the disclaimer, and the account's trade
  history lists it.
- **TC023 (Pass, live):** production build on Render, warm (the service was already awake).
  Dashboard: all API data in by 1.16 s, slowest call `/portfolio/history` at 0.65 s, first
  paint 1.85 s. BTC page: all data by 1.11 s, first paint 1.58 s. The first paint is late
  because the browser pane was in the background, so these are upper bounds. A cold start after
  Render's idle sleep is slower; that is the free hosting tier.
- **TC028 (Pass, live):** the trader account opening /admin sees "You don't have access to
  this page", and both admin calls return 403.
- **TC021 (live not run):** the signed-in live account is not in `ADMIN_EMAILS`, so the
  admin audit view was not checked by hand. The automated tests cover it.
- **TC007, TC008 (local only):** linking and funding on live need a brand-new account with a real
  inbox. They were run locally on a fresh account, and the live site was set up the same way in
  T18 (#100, #101).

## 2. Traceability

Requirements from the INFO 4190 report, mapped to the test cases that cover them. Status: **Met**
when every v1 case for it passes.

| Requirement | Test cases | Status |
|---|---|---|
| FR-01 Account and sign-in | TC001, TC002, TC003, TC006, TC032, TC033, TC034 | Met |
| FR-02 Link a sandbox bank (Unit, was Plaid) | TC007 | Met |
| FR-03 Fund the practice wallet | TC008, TC009 | Met (message defect #126 fixed in #128) |
| FR-04 Dashboard and portfolio | TC010, TC040 | Met |
| FR-05 Market data | TC011, TC012, TC026, TC035, TC036 | Met |
| FR-06 Buy and sell (and convert) | TC013, TC014, TC015, TC016, TC024, TC025, TC029, TC037, TC038, TC039 | Met |
| FR-07 Order review | TC013, TC037, TC038 | Met |
| FR-08 Receipts and records | TC014, TC016, TC024, TC025, TC029, TC038 | Met |
| FR-09 Watchlist | TC017, TC041 | Met |
| FR-10 AI advisor | TC018, TC020, TC027 | Not in v1 (v2) |
| FR-11 AI advisor logging | TC019, TC020 | Not in v1 (v2) |
| FR-12 Admin page | TC021, TC028, TC042, TC043 | Met |
| NFR-01 Session security | TC002, TC003, TC028, TC043 | Met |
| NFR-02 CSRF protection | TC004 | Met |
| NFR-03 Token rotation and revocation | TC005, TC006, TC033, TC034, TC042 | Met |
| NFR-04 Bank token confinement | TC031 | Met |
| NFR-05 Resilience to provider and database failures | TC012, TC026, TC029 (TC027 is v2) | Met |
| NFR-06 Performance (about 2 s) | TC023 | Met (local and live, warm; see the TC023 note) |
| NFR-07 Usability for beginners | TC030 | Met: real first-time users, plus T21 fixes (#141) |
| NFR-08 Practice-mode disclaimer | TC022, TC038 (TC018 is v2) | Met |
| NFR-09 Audit logging | TC004, TC021, TC028, TC032, TC033, TC034, TC039, TC042, TC043 (TC019 is v2) | Met |
| NFR-10 AI advisor timeout | TC027 | Not in v1 (v2) |

Code comments now use the report's numbers: the stale-price checks are labelled TC026 (they were
TC012 in `MarketServiceTest` and `CoinGeckoProperties`), the TC016 label moved from the
bad-order test to the sell test in `TradeIntegrationTest`, and the TC023 label was taken off the
portfolio API (`PortfolioService`, `PortfolioIntegrationTest`, `docs/openapi.yaml`), since
nothing there measures load time.

## 3. New test cases (TC032 to TC043)

Same format as the 4190 report (scenario, input, expected output, requirement), plus the
automated tests that cover each case. "Manual" cases are run by hand in the browser and recorded
with a screenshot under `docs/testing/evidence/`.

| TC | Scenario | Input | Expected output | Requirement |
|---|---|---|---|---|
| TC032 | Login rate limit (F3) | Five failed logins for one email within 15 minutes, then a sixth attempt with the right password | The sixth attempt is refused with 429 `RATE_LIMITED` and a "try again in N minutes" message. Each refusal is audited as `LOGIN_RATE_LIMITED`. The lock lifts once the failures are older than 15 minutes. One IP is limited to 20 failures across all emails | FR-01, NFR-09 |
| TC033 | Forgot password (F4) | Request a reset for a registered email, open the emailed link, set a new password | One email with a single-use link valid for 1 hour (only its hash is stored). The new password works, the old one does not, and every refresh session is revoked. An unknown email gets the same response but no email. A used or expired link is refused | FR-01, NFR-03, NFR-09 |
| TC034 | Account settings (F5) | On Settings: change the display name; change the password with the right and then a wrong current password; press "Sign out of all devices" | The new name shows at once. A password change keeps this browser signed in and revokes other devices. A wrong current password is a field error, audited as `PASSWORD_CHANGE_FAILED`, and five wrong tries lock the form. Sign out everywhere revokes every session and clears the cookies | FR-01, NFR-03, NFR-09 |
| TC035 | 30 coins with sorting (F6) | Open Markets; sort by each column; search "sol" | 30 coins are listed with price, 24h change and market cap, and no stablecoins. Each column sorts both ways (rank, name, price, change, market cap). The search narrows the list to matching coins | FR-05 |
| TC036 | Live chart and zoom (F7) | Open a coin page (Live range); wait for a price refresh; drag across the chart; press zoom in, zoom out and reset | The Live chart shows the last 24 hours with a live dot, and a new point is added when prices refresh (not while they are stale). Dragging zooms to the selection; the buttons, pinch or Ctrl+scroll zoom around the pointer; reset or double-click returns to the full range | FR-05 |
| TC037 | Amount slider and quick amounts (F2) | On the Buy tab, drag the slider to 50%, then press +$10 and +$1,000; on the Sell tab, drag to 100% | The slider ranges over the cash on a buy and the coins held on a sell, snaps at 25/50/75/100%, and keeps in step with the amount box. A quick amount that would pass the cash is disabled. 100% on a sell is the exact holding, with no rounding up | FR-06, FR-07 |
| TC038 | Coin-to-coin conversion (F8) | Convert 5 SOL to ETH on the Convert tab and confirm | The review shows the 0.5% fee (rounded up, at least $0.01) and the ETH to be received. After confirm, the receipt shows both legs and the fee, SOL goes down, ETH goes up, and the cash balance is unchanged. The new ETH's average cost includes the fee. Audited as `CONVERSION_EXECUTED` | FR-06, FR-07, FR-08, NFR-08 |
| TC039 | Conversion beyond the holding (F8) | Convert more SOL than is held | Refused with 422 `INSUFFICIENT_HOLDINGS` and audited as `CONVERSION_REJECTED`; no trade, holding or ledger change | FR-06, NFR-09 |
| TC040 | Position card on the coin page (F1) | Open the page of a coin that is held, then of one that is not | For a held coin: value, quantity, average cost, share of portfolio and unrealized P&L, matching the Portfolio page. For a coin not held: "You don't own any X yet" and the cash available to buy with | FR-04 |
| TC041 | Remove from the watchlist (FR-09) | Watch BTC, then remove it with the X on the dashboard Watchlist card (or Watching on the coin page) | BTC leaves `watchlist_items` and the dashboard card. Adding or removing twice changes nothing. A coin Horizon doesn't list is refused with 404 `UNKNOWN_ASSET`. Another user's watchlist is never shown | FR-09 |
| TC042 | Admin demo reset (FR-12) | An admin presses "Reset demo data" on the Admin page and confirms | The demo account is deleted and rebuilt with 30 days of history ending today; no other account changes. Its refresh sessions are deleted, so a demo user who is signed in is signed out. Audited as `ADMIN_DEMO_RESET` with the admin's email. Without the CSRF token the request is refused | FR-12, NFR-03, NFR-09 |
| TC043 | Admin role from `ADMIN_EMAILS` (FR-12) | Set `ADMIN_EMAILS` to one registered account and restart the backend; then remove it and restart again | The listed account becomes ADMIN and sees the Admin link after signing in again; audited as `ADMIN_ROLE_GRANTED`. Once removed from the list it goes back to TRADER (`ADMIN_ROLE_REVOKED`) and admin calls return 403 | FR-12, NFR-01, NFR-09 |

### Automated tests behind each new case

Backend tests run with `cd backend && ./mvnw verify`; frontend tests with `cd frontend && npm test`.

| TC | Automated coverage | Manual check |
|---|---|---|
| TC032 | `LoginRateLimitIntegrationTest`: `fiveFailuresLockTheEmailEvenForTheRightPassword`, `fourFailuresStillAllowTheRightPassword`, `unknownEmailsAreLimitedTheSameWay`, `oneIpTryingManyEmailsIsLimited`, `theLockLiftsOnceTheFailuresAreOlderThanTheWindow` | The login form shows the wait message |
| TC033 | `PasswordResetIntegrationTest`: `knownEmailGetsASingleUseLinkAndOnlyTheHashIsStored`, `unknownEmailLooksTheSameButSendsNothing`, `resetSetsTheNewPasswordAndSignsOutEveryDevice`, `aLinkWorksOnce`, `anExpiredLinkIsRefused`, `bothEndpointsNeedCsrf` | Locally, using the link from Mailpit |
| TC034 | `AccountSettingsIntegrationTest`: `renameTrimsAndReturnsTheUser`, `changingThePasswordSignsOutOtherDevicesButKeepsThisOne`, `aWrongCurrentPasswordIsAFieldErrorAndAudited`, `fiveWrongCurrentPasswordsLockTheForm`, `signOutEverywhereRevokesEveryDeviceAndClearsCookies` | Settings page |
| TC035 | `TrackedAssetTest`: `listsThirtyCoinsWithUniqueTickersAndCoinGeckoIds`, `stablecoinsAreNotListed`; `MarketControllerTest`: `listReturnsQuotesWithDecimalStringsAndFreshness` | Sorting and search on the Markets page |
| TC036 | `chart-zoom.test.ts` (`clampDomain`, `zoomAround`, `timeAtX`) | Live dot, new points and zoom on a coin page |
| TC037 | `amounts.test.ts` (`slider`, `quick amounts`, `percentOf`) | Buy and Sell tabs |
| TC038 | `ConversionIntegrationTest`: `convertSellsOneCoinAndBuysAnotherWithTheFeeAndCashUnchanged`, `replayingAKeyReturnsTheOriginalReceiptWithoutConvertingTwice`, `aFailureOnTheBuyLegRollsEverythingBack`; `ConversionPricingTest`; `conversion.test.ts` | Review modal and receipt |
| TC039 | `ConversionIntegrationTest`: `convertingMoreThanIsHeldIsRefusedAndAudited` | Error shown on the Convert tab |
| TC040 | None (display only) | Coin page for a held and a not-held coin |
| TC041 | `WatchlistIntegrationTest`: `addingTwiceKeepsOneRowAndRemovingTakesItOff`, `aCoinHorizonDoesNotListIsRefused`, `eachUserSeesOnlyTheirOwnWatchlist`, `changesNeedASessionAndACsrfToken` (PR #124) | Dashboard Watchlist card |
| TC042 | `AdminIntegrationTest`: `theDemoResetRebuildsOnlyTheDemoAccountAndIsAudited` (PR #125) | Admin page, where `DEMO_EMAIL` and `DEMO_PASSWORD` are set |
| TC043 | `AdminIntegrationTest`: `adminEmailsIsTheWholeList`, plus the grant in `setUp` (PR #125) | Restart with and without `ADMIN_EMAILS` |

The watchlist and admin tests run once PRs #124 and #125 are merged. With those merged, the
report's own watchlist and admin cases are run too, instead of being marked "Not in v1":
TC017 (add to watchlist, `WatchlistIntegrationTest.anAddedCoinIsSavedAndShowsOnTheDashboard`),
TC021 (admin audit view, `AdminIntegrationTest.anAdminSeesSecurityEventsNewestFirst`) and TC028
(unauthorized admin access, `AdminIntegrationTest.aTraderIsRefusedAndTheAttemptIsAudited`).

## 4. Defects

| ID | Case | Defect | Severity | Issue |
|---|---|---|---|---|
| D1 | TC009 | A negative deposit (−500) is refused, but the onboarding form says "Use a number with at most 2 decimal places." instead of the "greater than $0.00" message: the minus sign fails the number pattern before the amount check runs | Minor (wording only; no money moves) | [#126](https://github.com/Shahrezf/horizon-trading-portal/issues/126), fixed in #128 |

No case failed.
