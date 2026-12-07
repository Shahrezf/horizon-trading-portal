-- V4: sandbox banking (T11, FR-02, FR-03, NFR-04).
-- Each user gets a Unit sandbox checking account (bank_accounts) and an Alpaca
-- Broker sandbox brokerage account (brokerage_accounts), linked over sandbox ACH.
-- Funding the practice wallet moves money Unit -> Alpaca (deposits).
--
-- Provider ids are plain text. No provider tokens are stored: Unit and Alpaca are
-- called with one server-side key. The full Unit account number is never stored,
-- only the last 4 digits (account_mask). Cash and buying power are read live
-- from Alpaca, so there is no cash_balance column here.
--
-- Linking runs step by step and saves each provider id as soon as it exists, so a
-- retry resumes instead of opening duplicate accounts. Most columns are therefore
-- nullable until their step has run.

-- ---------------------------------------------------------------- bank_accounts
-- status is the state of the whole link (both accounts plus the ACH relationship):
-- PENDING until every step is done, ACTIVE after, FAILED when a provider refused.
CREATE TABLE bank_accounts (
    id                     UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    unit_application_id    VARCHAR(64),
    unit_customer_id       VARCHAR(64),
    unit_account_id        VARCHAR(64),
    routing_number         VARCHAR(9),
    account_mask           VARCHAR(4),
    starting_balance_at    TIMESTAMPTZ, -- when the sandbox starting balance was paid in
    status                 VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT bank_accounts_user_id_key       UNIQUE (user_id),
    CONSTRAINT bank_accounts_status_check      CHECK (status IN ('PENDING', 'ACTIVE', 'FAILED')),
    CONSTRAINT bank_accounts_routing_format    CHECK (routing_number ~ '^[0-9]{9}$'),
    CONSTRAINT bank_accounts_mask_format       CHECK (account_mask ~ '^[0-9]{1,4}$')
);

-- ---------------------------------------------------------------- brokerage_accounts
-- status and crypto_status mirror Alpaca's own values (SUBMITTED, APPROVED,
-- ACTIVE, ...), so they are not constrained to a fixed list here.
CREATE TABLE brokerage_accounts (
    id                         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    alpaca_account_id          VARCHAR(64) NOT NULL,
    alpaca_account_number      VARCHAR(32),
    alpaca_ach_relationship_id VARCHAR(64),
    ach_relationship_status    VARCHAR(32),
    status                     VARCHAR(32) NOT NULL,
    crypto_status              VARCHAR(32),
    created_at                 TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at                 TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT brokerage_accounts_user_id_key           UNIQUE (user_id),
    CONSTRAINT brokerage_accounts_alpaca_account_id_key UNIQUE (alpaca_account_id)
);

-- ---------------------------------------------------------------- deposits
-- One row per Idempotency-Key. request_hash detects the same key sent with a
-- different body (409 IDEMPOTENCY_KEY_REUSED). unit_payment_id is saved before
-- the Alpaca step runs, so a retry of a FAILED deposit never pays out of Unit twice.
CREATE TABLE deposits (
    id                 UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id            UUID          NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    bank_account_id    UUID          NOT NULL REFERENCES bank_accounts (id) ON DELETE CASCADE,
    amount             NUMERIC(18,2) NOT NULL,
    idempotency_key    UUID          NOT NULL,
    request_hash       VARCHAR(64)   NOT NULL,
    unit_payment_id    VARCHAR(64),
    alpaca_transfer_id VARCHAR(64),
    status             VARCHAR(16)   NOT NULL DEFAULT 'PENDING',
    cash_balance_after NUMERIC(18,2),
    error_code         VARCHAR(64),
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT deposits_user_idempotency_key UNIQUE (user_id, idempotency_key),
    CONSTRAINT deposits_amount_range         CHECK (amount > 0 AND amount <= 1000000),
    CONSTRAINT deposits_status_check         CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),
    CONSTRAINT deposits_request_hash_format  CHECK (request_hash ~ '^[0-9a-f]{64}$')
);

CREATE INDEX deposits_user_status_idx ON deposits (user_id, status);
