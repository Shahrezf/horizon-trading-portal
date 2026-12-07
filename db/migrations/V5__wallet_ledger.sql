-- V5: Horizon's own wallet ledger (T11, FR-03, FR-04)
--
-- The practice wallet's cash is now Horizon's own record, not Alpaca's balance. A
-- deposit is credited here as soon as the Unit debit succeeds, so the user can trade
-- at once; the matching Alpaca ACH transfer settles in the background. If Alpaca
-- rejects it, a reversal entry takes the credit back. Trades (T13) will add their
-- own entry types.
--
-- Entries are append-only: cash = SUM(amount) for the user. Never UPDATE or DELETE
-- an entry; correct a mistake with a new one.

-- ---------------------------------------------------------------- ledger_entries
CREATE TABLE ledger_entries (
    id         BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    kind       VARCHAR(32)   NOT NULL,
    amount     NUMERIC(18,2) NOT NULL, -- signed: credits > 0, debits < 0
    deposit_id UUID          REFERENCES deposits (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT ledger_entries_kind_check   CHECK (kind IN ('DEPOSIT', 'DEPOSIT_REVERSAL')),
    CONSTRAINT ledger_entries_amount_check CHECK (amount <> 0),
    -- A deposit is credited once and reversed at most once, whatever retries happen
    CONSTRAINT ledger_entries_deposit_kind UNIQUE (deposit_id, kind)
);

CREATE INDEX ledger_entries_user_idx ON ledger_entries (user_id);

-- ---------------------------------------------------------------- deposits
-- status is now the user's view: COMPLETED once credited to the ledger, FAILED if
-- the Unit debit failed or the credit was reversed. PENDING only while the Unit
-- debit is in flight. settlement tracks the Alpaca side separately:
--   WAITING  credited, the ACH transfer is not created yet (e.g. ACH link not approved)
--   SENT     the ACH transfer exists and is clearing
--   SETTLED  Alpaca received the money
--   REJECTED Alpaca refused it; the credit was reversed
ALTER TABLE deposits ADD COLUMN settlement VARCHAR(16);
ALTER TABLE deposits ADD CONSTRAINT deposits_settlement_check
    CHECK (settlement IN ('WAITING', 'SENT', 'SETTLED', 'REJECTED'));

UPDATE deposits SET settlement = 'SETTLED' WHERE status = 'COMPLETED';
UPDATE deposits
   SET settlement = CASE WHEN alpaca_transfer_id IS NULL THEN 'WAITING' ELSE 'SENT' END,
       status     = 'COMPLETED'
 WHERE status = 'PENDING' AND unit_payment_id IS NOT NULL;

-- Credit every deposit that already counts, so existing wallets keep their cash
INSERT INTO ledger_entries (user_id, kind, amount, deposit_id, created_at)
SELECT user_id, 'DEPOSIT', amount, id, created_at
  FROM deposits
 WHERE status = 'COMPLETED';

CREATE INDEX deposits_settlement_idx ON deposits (settlement)
    WHERE settlement IN ('WAITING', 'SENT');
