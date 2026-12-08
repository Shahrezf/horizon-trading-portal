-- V11: show amounts in CAD (G9, FR-04 to FR-08)
--
-- display_currency is the user's choice of USD or CAD for showing amounts. Money stays
-- in USD everywhere: the ledger, trades, conversions, deposits and the sandbox bank.
--
-- fx_rate is the USD to CAD rate (CAD per 1 USD) used when the user entered the order
-- or deposit in CAD; the backend converted the CAD amount to USD at this rate. NULL when
-- it was entered in USD. Receipts show it, so a receipt always shows the rate used.

ALTER TABLE users
    ADD COLUMN display_currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    ADD CONSTRAINT users_display_currency_check CHECK (display_currency IN ('USD', 'CAD'));

ALTER TABLE trades
    ADD COLUMN fx_rate NUMERIC(12, 6),
    ADD CONSTRAINT trades_fx_rate_positive CHECK (fx_rate > 0);

ALTER TABLE conversions
    ADD COLUMN fx_rate NUMERIC(12, 6),
    ADD CONSTRAINT conversions_fx_rate_positive CHECK (fx_rate > 0);

ALTER TABLE deposits
    ADD COLUMN fx_rate NUMERIC(12, 6),
    ADD CONSTRAINT deposits_fx_rate_positive CHECK (fx_rate > 0);
