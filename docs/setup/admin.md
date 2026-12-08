# Admin page (FR-12)

The admin page at `/admin` has two tools:

- **Audit log** (TC021): every security, trading, banking, account and admin event from
  `audit_log`, newest first, with a filter by event type. It shows the account, the event's
  details and the IP address.
- **Reset demo data**: deletes the demo account and builds it again with 30 days of history
  ending today (the same as `DEMO_RESET=true`, without a restart). No other account is touched.
  The demo account's sessions are deleted with it, so anyone signed in as the demo user is signed
  out (NFR-03). It needs `DEMO_EMAIL` and `DEMO_PASSWORD` (see [demo-account.md](demo-account.md)),
  but not `DEMO_SEED_ENABLED`.

Only accounts with the ADMIN role see the Admin link or can use `/api/v1/admin/*`. Anyone else
gets a 403, which is recorded as a `FORBIDDEN` event (TC028).

## Making an account an admin

1. Register the account as usual and verify its email.
2. Set `ADMIN_EMAILS` to its email (comma-separated for more than one): in `.env` locally, or in
   the Render dashboard for the live site.
3. Restart the backend. On startup it gives the listed accounts the ADMIN role and takes the role
   away from any admin not on the list. Each change is audited (`ADMIN_ROLE_GRANTED`,
   `ADMIN_ROLE_REVOKED`).
4. Sign out and in again (or wait up to 15 minutes): the role travels in the access token.

Use a separate admin account rather than the demo account. If the demo account is an admin and
resets itself, it is signed out (it is still an admin after the rebuild).

## What is audited

| Event | When |
|---|---|
| `ADMIN_ROLE_GRANTED`, `ADMIN_ROLE_REVOKED` | `ADMIN_EMAILS` changed the role at startup |
| `ADMIN_DEMO_RESET` | An admin reset the demo account (detail: admin email, trades, conversions) |
| `FORBIDDEN` | A non-admin called an admin endpoint (detail: method and path) |

Viewing the audit log is read-only and is not itself recorded.
