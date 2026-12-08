-- V10: watchlist (FR-09, TC017)
--
-- The coins a user follows, shown on the dashboard's Watchlist card. One row per
-- (user, coin); adding a coin twice is a no-op. symbol is a ticker Horizon lists
-- (TrackedAsset); the backend checks it, as it does for holdings and trades.

CREATE TABLE watchlist_items (
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    symbol     VARCHAR(10) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT watchlist_items_pkey PRIMARY KEY (user_id, symbol),
    CONSTRAINT watchlist_items_symbol_format CHECK (symbol ~ '^[A-Z0-9]{2,10}$')
);
