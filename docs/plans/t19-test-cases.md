# T19: run the v1 test cases and update traceability (#46)

**Status:** run on Dec 7; results in `docs/testing/test-report.md` (in review). New cases TC032
to TC043 confirmed by Shahrez on Dec 7 and written there. Prepared Dec 7, 2026, after feedback round 1 (F1 to F8) and the demo
account (#123) were merged.

**Done when (from #46):** every v1 test case has a recorded result, and the traceability table is
updated.

**Deliverable:** `docs/testing/test-report.md`, with these sections:

- A results table with one row per test case: ID, scenario, how it was run (automated test name,
  or manual steps), where it ran (local or live), result (Pass, Fail or Not in v1), date, and
  evidence (test class, screenshot or PR).
- The updated traceability table (requirement to test cases), with a status per requirement.
- The new test cases for features added after the 4190 report (TC032 onward).
- Defects found, each with an issue link.

T22 reuses this report.

## Source

The test cases and the traceability table come from the INFO 4190 Final Report, sections 4.2 and
4.3. The PDF is outside the repo: `INFO 4290/Files/INFO4190_FinalReport_Group6 (2).pdf`.

Two things changed since that report:

- **Plaid became Unit + Alpaca.** TC007 ("Select Plaid Sandbox test bank") and TC031 ("Plaid
  token confinement") are now run against the Unit sandbox link. Record the substitution in the
  report.
- **Scope.** FR-10 and FR-11 (AI advisor) are v2; their test cases are recorded as "Not in v1",
  with the reason. FR-09 (watchlist, PR #124) and FR-12 (admin, PR #125) were built on Dec 7, so
  TC017, TC021 and TC028 are run once those PRs are merged.

## The 31 test cases and where each stands

"Automated" means a backend test already covers the case. Re-run it with `./mvnw verify` and
cite the test class. "Manual" means the case is run by hand in the browser and recorded with a
screenshot.

| TC | Scenario | Req | Current coverage | T19 action |
|---|---|---|---|---|
| TC001 | Invalid login (password empty) | FR-01 | `AuthIntegrationTest` | Cite test; check the "Password is required." message in the UI |
| TC002 | Successful login | FR-01, NFR-01 | `AuthIntegrationTest` | Cite test; manual: cookies are HttpOnly in DevTools |
| TC003 | Missing or tampered session | FR-01, NFR-01 | `AuthIntegrationTest`, `SecurityBaselineTest` | Cite tests; manual: open /dashboard logged out |
| TC004 | CSRF missing on a state change | NFR-02, NFR-09 | `AuthIntegrationTest`, `SecurityBaselineTest` | Cite tests; check the `audit_log` row |
| TC005 | Refresh-token reuse | NFR-03 | `AuthIntegrationTest` | Cite test |
| TC006 | Logout revocation | NFR-03 | `AuthIntegrationTest` | Cite test; manual logout |
| TC007 | Link a sandbox bank | FR-02 | `BankingIntegrationTest` | Cite test; manual on live (Unit, not Plaid) |
| TC008 | Fund the wallet with 10,000 | FR-03 | `BankingIntegrationTest` | Cite test; manual on live |
| TC009 | Invalid funding amount (−500) | FR-03 | `BankingIntegrationTest` | Cite test; manual: UI error, balance unchanged |
| TC010 | Dashboard loads | FR-04 | `PortfolioIntegrationTest` | Cite test; manual, including the Watchlist card (#124) |
| TC011 | Market data loads (BTC page) | FR-05 | None | Manual: price, chart, stats and buy/sell panel. Consider a `MarketController` test |
| TC012 | CoinGecko 429 fallback | FR-05, NFR-05 | `CoinGeckoClientTest`, `MarketServiceTest` | Cite tests; manual with WireMock locally if practical |
| TC013 | Buy order review | FR-06, FR-07 | `TradeIntegrationTest` | Cite test; manual: the review modal appears before confirm |
| TC014 | Successful buy | FR-06, FR-08 | `TradeIntegrationTest` | Cite test; manual: receipt, holdings and cash update |
| TC015 | Buy more than the cash balance | FR-06 | `TradeIntegrationTest` | Cite test; manual: error shown, no trade |
| TC016 | Successful sell | FR-06, FR-08 | `TradeIntegrationTest` | Cite test; manual |
| TC017 | Add to watchlist | FR-09 | `WatchlistIntegrationTest` (#124) | Cite test; manual: Watch on a coin page, then the dashboard card |
| TC018 | AI advisor query | FR-10, NFR-08 | None | Not in v1 |
| TC019 | AI advisor logging | FR-11, NFR-09 | None | Not in v1 |
| TC020 | LLM fallback branch | FR-10, FR-11 | None | Not in v1 |
| TC021 | Admin audit view | FR-12, NFR-09 | `AdminIntegrationTest` (#125) | Cite test; manual: Admin page with `ADMIN_EMAILS` set |
| TC022 | Disclaimer visibility | NFR-08 | None | Manual: dashboard, order review, receipt (also conversion review and receipt) |
| TC023 | Performance (about 2 s) | NFR-06 | None (the 2 s target isn't measured) | Manual: DevTools or Lighthouse timings for dashboard and market pages, locally and on live (note Render's cold start) |
| TC024 | Concurrent buy and sell | FR-06, FR-08 | `TradeIntegrationTest` | Cite test |
| TC025 | Duplicate submit, one Idempotency-Key | FR-06, FR-08 | `TradeIntegrationTest` | Cite test (also `ConversionIntegrationTest`) |
| TC026 | Stale market price | FR-05, NFR-05 | `MarketServiceTest`, `PriceSnapshotStoreIntegrationTest`, `TradeIntegrationTest` | Cite tests |
| TC027 | AI advisor timeout | FR-10, NFR-05, NFR-10 | None | Not in v1 unless T17 (backend to FastAPI stub with a 5 s timeout) is built first; then run it |
| TC028 | Unauthorized admin access | FR-12, NFR-01, NFR-09 | `AdminIntegrationTest` (#125) | Cite test; manual: a trader opens /admin, then check the `FORBIDDEN` row |
| TC029 | Rollback on a database failure | FR-06, FR-08, NFR-05 | `TradeIntegrationTest` | Cite test |
| TC030 | Beginner onboarding usability | NFR-07 | None | Shared with T21: a first-time user goes from register to a funded dashboard without help |
| TC031 | Bank token confinement | NFR-04 | `BankingIntegrationTest` | Cite test; manual: no Unit or Alpaca ids or tokens in browser storage or responses |

**Code comments use some numbers differently.** In `MarketServiceTest` the stale-price check is
labelled TC012, but the report calls it TC026. `PortfolioIntegrationTest` is labelled TC023, but
it doesn't measure load time. Fix these labels in the T19 PR so the code matches the report.

## New test cases to add (TC032 onward)

These features were added after the 4190 report, in feedback round 1, and have no test cases yet.
Write each one in the same format (scenario, input, expected output, requirement) and run it.

| New TC | Feature | Existing tests to cite |
|---|---|---|
| TC032 | Login rate limit: too many failed logins are refused for a while and audited (F3) | Check the F3 tests from #118 |
| TC033 | Forgot password: email link, reset, old sessions revoked (F4) | Check the F4 tests from #118 |
| TC034 | Settings: change password or display name (F5) | Check the F5 tests from #118 |
| TC035 | 30 coins with sorting on the market list (F6) | Manual |
| TC036 | Live chart and zoom (F7) | `chart-zoom.test.ts`; manual |
| TC037 | Amount slider and quick amounts (F2) | `amounts.test.ts`; manual |
| TC038 | Coin-to-coin conversion: 0.5% fee shown, cash unchanged, receipt (F8) | `ConversionIntegrationTest`, `ConversionPricingTest`, `conversion.test.ts` |
| TC039 | Conversion with more than the coin held is refused | `ConversionIntegrationTest` |
| TC040 | Position card on the coin page (F1) | Manual |
| TC041 | Remove from the watchlist (FR-09) | `WatchlistIntegrationTest` (#124) |
| TC042 | Admin demo reset: only the demo account, sessions revoked, audited (FR-12) | `AdminIntegrationTest` (#125) |
| TC043 | `ADMIN_EMAILS` grants and revokes the admin role, audited (FR-12) | `AdminIntegrationTest` (#125) |

Numbering confirmed with Shahrez on Dec 7. The full definitions are in the test report, section 3.

## How to run

1. **Branch:** `feature/T19-test-cases`. Commit this plan on it first.
2. **Automated:** `cd backend && ./mvnw verify` (Docker must be running), and
   `cd frontend && npm test`. Record the totals and the test class for each case.
3. **Manual, locally:** `docker compose up --build -d`, with `MAIL_PROVIDER=smtp` so mail goes to
   Mailpit at http://localhost:8025. Use a fresh account for the onboarding cases (TC007 to TC009)
   and the demo account (`.env.demo`) for the dashboard, trade and history cases.
4. **Manual, live (https://horizon.shahrez.com):** Shahrez signs in and places the trades. Claude
   can't enter passwords or trade on the live site; it checks read-only in the browser pane.
5. **Evidence:** save screenshots under `docs/testing/evidence/TCxxx.png`. Keep them small, and
   show no real email addresses.
6. **Defects:** open one issue per failure (`fix/...` branch), and link it in the report.
7. Update `docs/Horizon_Demo_Roadmap.md` (T19 row and "Next steps") and the CLAUDE.md "Current
   focus" line. Then open the PR with "Closes #46".

## Not part of T19

- T20 (security and concurrency pass, #47): IDOR and CSRF checks on every endpoint.
- T21 (usability, #48): TC030 is shared, so record it once and reference it from both.
- AI advisor features: v2 unless Shahrez decides otherwise.
