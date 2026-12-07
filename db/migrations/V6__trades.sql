-- V6: trade engine (T13, FR-06 to FR-08, TC013 to TC016, TC024, TC025, TC029)
--
-- Trades are filled by Horizon against its own ledger at the backend's market price
-- (decided Dec 7): no order goes to Alpaca. One trade writes, in one transaction,
-- a trades row, one ledger entry (cash out for a buy, cash in for a sell) and the
-- user's holdings row. The user's row in users is locked FOR UPDATE first, so two
-- orders from the same user run one after the other and can never overspend.
--
-- Money is NUMERIC(18,2), prices and coin quantities NUMERIC with 8 decimal places.

-- ---------------------------------------------------------------- trades
-- One row per Idempotency-Key. request_hash detects the same key sent with a
-- different body (409 IDEMPOTENCY_KEY_REUSED). cash_after and holding_after are the
-- receipt's values, kept so a replay returns exactly the original receipt.
CREATE TABLE trades (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    symbol          VARCHAR(10)   NOT NULL,
    side            VARCHAR(4)    NOT NULL,
    quantity        NUMERIC(28,8) NOT NULL,
    price           NUMERIC(24,8) NOT NULL,
    total           NUMERIC(18,2) NOT NULL, -- quantity x price; no fees in practice mode
    cash_after      NUMERIC(18,2) NOT NULL,
    holding_after   NUMERIC(28,8) NOT NULL,
    price_source    VARCHAR(16)   NOT NULL, -- market freshness source: live or cache
    price_as_of     TIMESTAMPTZ   NOT NULL,
    idempotency_key UUID          NOT NULL,
    request_hash    VARCHAR(64)   NOT NULL,
    executed_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT trades_user_idempotency_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT trades_side_check           CHECK (side IN ('BUY', 'SELL')),
    CONSTRAINT trades_symbol_format        CHECK (symbol ~ '^[A-Z0-9]{2,10}$'),
    CONSTRAINT trades_quantity_positive    CHECK (quantity > 0),
    CONSTRAINT trades_price_positive       CHECK (price > 0),
    CONSTRAINT trades_total_positive       CHECK (total > 0),
    CONSTRAINT trades_holding_after_check  CHECK (holding_after >= 0),
    CONSTRAINT trades_request_hash_format  CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX trades_user_executed_idx ON trades (user_id, executed_at DESC);

-- ---------------------------------------------------------------- holdings
-- The user's current position per coin, updated by each trade under the row locks.
-- A position sold down to zero is deleted. average_cost is the average buy price
-- per coin (cash paid / coins bought); a sell leaves it unchanged.
CREATE TABLE holdings (
    id           UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id      UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    symbol       VARCHAR(10)   NOT NULL,
    quantity     NUMERIC(28,8) NOT NULL,
    average_cost NUMERIC(24,8) NOT NULL,
    updated_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT holdings_user_symbol_key    UNIQUE (user_id, symbol),
    CONSTRAINT holdings_quantity_positive  CHECK (quantity > 0),
    CONSTRAINT holdings_average_cost_check CHECK (average_cost >= 0)
);

-- ---------------------------------------------------------------- ledger_entries
-- Trades move cash through the same append-only ledger as deposits:
--   TRADE_BUY  amount < 0, the cost of a buy
--   TRADE_SELL amount > 0, the proceeds of a sell
-- Every entry belongs to exactly one deposit or one trade.
ALTER TABLE ledger_entries ADD COLUMN trade_id UUID REFERENCES trades (id) ON DELETE CASCADE;

ALTER TABLE ledger_entries DROP CONSTRAINT ledger_entries_kind_check;
ALTER TABLE ledger_entries ADD CONSTRAINT ledger_entries_kind_check
    CHECK (kind IN ('DEPOSIT', 'DEPOSIT_REVERSAL', 'TRADE_BUY', 'TRADE_SELL'));
ALTER TABLE ledger_entries ADD CONSTRAINT ledger_entries_one_source
    CHECK ((deposit_id IS NULL) <> (trade_id IS NULL));
ALTER TABLE ledger_entries ADD CONSTRAINT ledger_entries_trade_sign
    CHECK (kind NOT IN ('TRADE_BUY', 'TRADE_SELL')
           OR (kind = 'TRADE_BUY'  AND amount < 0 AND trade_id IS NOT NULL)
           OR (kind = 'TRADE_SELL' AND amount > 0 AND trade_id IS NOT NULL));
-- A trade moves cash exactly once
ALTER TABLE ledger_entries ADD CONSTRAINT ledger_entries_trade_id_key UNIQUE (trade_id);
