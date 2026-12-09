# T20 Security and concurrency review

Run on Dec 8, 2026 against `main` at 3f4a3bb (after feedback round 2). It covers NFR-01 to NFR-03
and NFR-09, and test cases TC003 to TC006 and TC028.

**Result:** every one of the 39 API endpoints passed. No code change was needed. The new tests run
in CI with `./mvnw verify`, so a future endpoint cannot skip these checks.

## How it was checked

1. **Endpoint inventory.** Every controller mapping was compared with `SecurityConfig` and
   `docs/openapi.yaml`.
   - The new test `EndpointSecurityIntegrationTest` lists all endpoints. For each one it records
     whether the endpoint is public, needs a session, or is admin only.
   - The test `everyEndpointIsInTheMatrix` reads Spring's live request mappings. It fails if an
     endpoint is added without being listed, and was checked by removing one entry.
2. **Session (TC003).**
   - Every endpoint that needs a session returns 401 `UNAUTHENTICATED` without one, even when the
     request carries a valid CSRF token.
   - Four kinds of forged token are refused with 401 on every endpoint: `alg: none`, a token
     signed with another key, a token with its signature stripped, and garbage. Earlier tests
     already cover expired and tampered tokens (`AuthIntegrationTest`).
3. **CSRF (TC004).**
   - Every state-changing endpoint returns 403 `CSRF_INVALID` with no token or a wrong one. This
     holds even with a valid session and on public endpoints such as login.
   - Each refusal is written to `audit_log` as `CSRF_REJECTED` (NFR-09), and the session keeps
     working afterwards.
4. **Roles (TC028).**
   - A trader gets 403 `FORBIDDEN` on all three admin endpoints.
   - A self-made token with `role: ADMIN` is refused with 401. The role only comes from a token
     the server signed.
5. **Cross-user access (IDOR).**
   - No endpoint takes a user id from the body, path or query. Every controller reads it from the
     signed `hz_access` cookie (`jwt.getSubject()`).
   - Lookups by id are scoped to the owner, for example `findByIdAndUserId` for trade and
     conversion receipts. Another user's id therefore gets the same 404 as an unknown id, so ids
     cannot be probed.
6. **Concurrency.** Several identical requests were started at the same moment (the new helper
   `Together`), and the results were checked.

## Endpoint matrix

| Area | Endpoints | Access | Cross-user test |
| --- | --- | --- | --- |
| Health, CSRF | `GET /health`, `GET /auth/csrf` | Public | none needed |
| Sign-in | `POST /auth/register`, `/login`, `/refresh`, `/logout` | Public (refresh: refresh cookie) | `AuthIntegrationTest` (TC005, TC006) |
| Emailed links | `POST /auth/verify-email`, `/password/forgot`, `/password/reset` | Public (token in the link) | `EmailVerificationIntegrationTest`, `PasswordResetIntegrationTest` |
| Account | `POST /auth/verify-email/resend`, `GET` and `PATCH /auth/me`, `POST /auth/me/tour`, `/auth/password`, `/auth/logout-all` | Session | `AccountSettingsIntegrationTest` |
| Bank | `GET`, `POST /bank/accounts` | Session | `BankingIntegrationTest.anotherUsersAccountIsNotFound` |
| Wallet | `GET /wallet`, `POST /wallet/deposits` | Session | same test: another user's bank account gives 404, no money moves |
| Market | `GET /market/fx`, `/market/assets`, `/market/assets/{symbol}`, `.../ohlc`, `.../series` | Session | public market data, no user data |
| Trades | `POST /trades/preview`, `POST /trades`, `GET /trades`, `GET /trades/{tradeId}` | Session | `TradeIntegrationTest.receiptsAndHistoryBelongToTheirOwner` |
| Conversions | `POST /trades/convert/preview`, `POST /trades/convert`, `GET /trades/conversions/{id}` | Session | `ConversionIntegrationTest.receiptsBelongToTheirOwnerAndHistoryShowsBothLegs` |
| Portfolio | `GET /portfolio`, `/portfolio/history` | Session | `PortfolioIntegrationTest.anotherUsersCoinsNeverShowUp` |
| Watchlist | `GET /watchlist`, `PUT` and `DELETE /watchlist/{symbol}` | Session | `WatchlistIntegrationTest.eachUserSeesOnlyTheirOwnWatchlist` |
| Admin (FR-12) | `GET /admin/audit`, `GET /admin/demo`, `POST /admin/demo/reset` | ADMIN | trader gets 403, audited |

All paths start with `/api/v1`. Every state-changing endpoint needs the CSRF header, including
the public ones.

## Concurrency

| Race | Guard | Test |
| --- | --- | --- |
| Many buys at once spend more than the cash | user row lock (`TradeService`) | `TradeIntegrationTest.concurrentBuysNeverSpendMoreThanTheCash` (existing) |
| Many sells at once sell more than is held | holding row lock | `TradeIntegrationTest.concurrentSellsNeverSellMoreThanIsHeld` (existing) |
| Same Idempotency-Key twice at once (trade, conversion) | unique key plus lock | `theSameKeySentTwiceAtOnce...` in both trade tests (existing) |
| Opposite conversions deadlock | locks taken in alphabetical order | `oppositeConversionsAtOnceDontDeadlockAndKeepEveryCoin` (existing) |
| Sells and conversions of one coin at once | the same holding row lock in both engines | **new:** `sellsAndConversionsOfOneCoinAtOnceNeverUseMoreThanIsHeld`: 12 orders for 1 SOL against 10 held, exactly 10 fill |
| Same deposit key from two tabs at once | `UserLocks` plus unique key (V4) | **new:** `theSameDepositKeySentTwiceAtOnceMovesMoneyOnce`: one Unit debit, one deposit row, $500 credited once |
| One refresh token used from two places at once | `PESSIMISTIC_WRITE` on the session row | **new:** `theSameRefreshTokenSentFromTwoPlacesAtOnceRotatesOnce`: at most one rotation, the family is revoked (TC005) |
| Same email registered twice at once | unique email index | **new:** `registeringTheSameEmailAtOnceMakesOneAccount`: one 201, the rest 409 |
| Same coin added to the watchlist twice at once | `ON CONFLICT DO NOTHING` | **new:** `addingTheSameCoinAtOnceKeepsOneRow` |

## Other checks

- **Input bounds.**
  - Page sizes are capped at 100 (trades, admin audit).
  - `days` only accepts the listed ranges.
  - `tz` must be a known IANA zone of at most 64 characters.
  - Amounts are validated `BigDecimal` values.
- **Error responses.** Errors are RFC 7807 with no stack traces (`include-stacktrace: never`).
  Actuator only exposes `health`.
- **Tokens.**
  - JWTs are HS256 only, with the key taken from `JWT_SIGNING_KEY`.
  - Default validators check `exp`.
  - All cookies are HttpOnly except `XSRF-TOKEN`.
  - `Secure` is on in production (`SECURE_COOKIES`).
- **Frontend headers.** `X-Frame-Options: DENY`, `nosniff`, `strict-origin-when-cross-origin`, and
  no `X-Powered-By`.
- **Dependencies.** `npm audit` shows only the known dev-only advisories (cross-spawn,
  minimatch), which never reach the browser.

## Open risks (accepted for v1)

1. **`UserLocks` is in memory.** It serialises deposits within one backend instance. Render runs
   one instance today. A second instance would need a database lock (noted in the class).
2. **No Content-Security-Policy header.** React escapes output and `dangerouslySetInnerHTML` is
   banned by ESLint, which limits XSS. A CSP would add defence in depth, but it needs nonce
   support for Next.js inline scripts. Candidate for after v1.
3. **Rate limits.** Login and password reset are limited per email and per IP. The resend
   verification email and wrong current passwords (change password) are limited too. Other
   endpoints rely on the session and CSRF only. That is acceptable for a practice portal with no real money.
4. **Refresh race across tabs.** Two tabs refreshing at the same instant look like reuse and sign
   the user out (the safe outcome, as tested). Within one tab, `client.ts` already shares a single
   refresh call.
