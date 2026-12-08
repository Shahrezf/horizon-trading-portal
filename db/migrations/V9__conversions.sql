-- V9: coin-to-coin conversion (F8, FR-06 to FR-08; design agreed Dec 7, plan item 5)
--
-- A conversion is "sell A, buy B" in one transaction at one price snapshot, with a 0.5%
-- fee. It writes one conversions row, two trades rows (SELL A, BUY B) that point at it,
-- and two ledger entries (TRADE_SELL +X, TRADE_BUY -X) that net to zero, so cash does
-- not change and the ledger rules stay as they are.
--
-- The conversion holds the client's Idempotency-Key: the two trades cannot share one
-- under trades_user_idempotency_key, and a retry must replay both legs together.

-- ---------------------------------------------------------------- conversions
-- One row per Idempotency-Key, written once: it is the receipt.
--   proceeds = from_quantity x from_price, rounded down to the cent (what A raised)
--   fee      = 0.5% of proceeds, rounded up to the cent, at least $0.01
--   to_quantity = (proceeds - fee) / to_price, rounded down to 8 places
CREATE TABLE conversions (
    id                 UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    from_symbol        VARCHAR(10)   NOT NULL,
    to_symbol          VARCHAR(10)   NOT NULL,
    from_quantity      NUMERIC(28,8) NOT NULL,
    to_quantity        NUMERIC(28,8) NOT NULL,
    from_price         NUMERIC(24,8) NOT NULL,
    to_price           NUMERIC(24,8) NOT NULL,
    proceeds           NUMERIC(18,2) NOT NULL,
    fee                NUMERIC(18,2) NOT NULL,
    from_holding_after NUMERIC(28,8) NOT NULL,
    to_holding_after   NUMERIC(28,8) NOT NULL,
    price_source       VARCHAR(16)   NOT NULL,
    price_as_of        TIMESTAMPTZ   NOT NULL,
    idempotency_key    UUID          NOT NULL,
    request_hash       VARCHAR(64)   NOT NULL,
    executed_at        TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT conversions_user_idempotency_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT conversions_symbols_differ       CHECK (from_symbol <> to_symbol),
    CONSTRAINT conversions_from_symbol_format   CHECK (from_symbol ~ '^[A-Z0-9]{2,10}$'),
    CONSTRAINT conversions_to_symbol_format     CHECK (to_symbol ~ '^[A-Z0-9]{2,10}$'),
    CONSTRAINT conversions_quantities_positive  CHECK (from_quantity > 0 AND to_quantity > 0),
    CONSTRAINT conversions_prices_positive      CHECK (from_price > 0 AND to_price > 0),
    CONSTRAINT conversions_fee_positive         CHECK (fee >= 0.01),
    CONSTRAINT conversions_fee_below_proceeds   CHECK (proceeds > fee),
    CONSTRAINT conversions_holdings_after_check CHECK (from_holding_after >= 0 AND to_holding_after > 0),
    CONSTRAINT conversions_request_hash_format  CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX conversions_user_executed_idx ON conversions (user_id, executed_at DESC);

-- ---------------------------------------------------------------- trades
-- A trade has its own Idempotency-Key, or belongs to a conversion that holds it.
-- fee is the conversion fee on the BUY leg (0 otherwise). That leg's total is the full
-- proceeds, fee included, so its ledger entry cancels the SELL leg's exactly.
ALTER TABLE trades ADD COLUMN conversion_id UUID REFERENCES conversions (id) ON DELETE CASCADE;
ALTER TABLE trades ADD COLUMN fee NUMERIC(18,2) NOT NULL DEFAULT 0;

ALTER TABLE trades ALTER COLUMN idempotency_key DROP NOT NULL;
ALTER TABLE trades ALTER COLUMN request_hash DROP NOT NULL;

ALTER TABLE trades ADD CONSTRAINT trades_key_or_conversion
    CHECK ((conversion_id IS NULL AND idempotency_key IS NOT NULL AND request_hash IS NOT NULL)
        OR (conversion_id IS NOT NULL AND idempotency_key IS NULL AND request_hash IS NULL));
ALTER TABLE trades ADD CONSTRAINT trades_fee_check
    CHECK (fee >= 0 AND (fee = 0 OR (conversion_id IS NOT NULL AND side = 'BUY')));
-- Exactly one SELL and one BUY per conversion
ALTER TABLE trades ADD CONSTRAINT trades_conversion_side_key UNIQUE (conversion_id, side);
