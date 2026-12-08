# Horizon test report (T19, #46)

**Status:** in progress. The new test cases (section 3) are written. The run of all cases
(section 1), the traceability table (section 2) and defects (section 4) are filled in as the run
goes. Plan: [`docs/plans/t19-test-cases.md`](../plans/t19-test-cases.md).

TC001 to TC031 come from the INFO 4190 Final Report, sections 4.2 and 4.3. TC032 onward are new:
they cover features added after that report (feedback round 1, F1 to F8) and the watchlist and
admin features (FR-09, FR-12) built in INFO 4290.

## 1. Results

To be filled in during the run: one row per test case with how it was run, where (local or
live), the result, the date and the evidence.

## 2. Traceability

To be filled in during the run.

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

None recorded yet.
