-- V7: saved prices for the market data fallback (T3, NFR-05, TC026)
--
-- The last good CoinGecko price list, one row per coin, overwritten after every
-- successful fetch (at most once per cache TTL, shared by all users). When CoinGecko
-- fails and the in-memory cache is empty (for example right after a restart), these
-- rows are served as source "snapshot" before falling back to generated mock data.
-- Snapshot prices older than app.coingecko.stale-after are flagged stale, so trading
-- stays paused on them.
--
-- Values keep CoinGecko's full precision: NUMERIC without a fixed scale.

CREATE TABLE price_snapshots (
    coin_id            VARCHAR(64)  PRIMARY KEY, -- CoinGecko id, e.g. bitcoin
    name               VARCHAR(100) NOT NULL,
    image_url          VARCHAR(512),
    price              NUMERIC      NOT NULL,
    change_24h_percent NUMERIC,
    market_cap         NUMERIC,
    volume_24h         NUMERIC,
    high_24h           NUMERIC,
    low_24h            NUMERIC,
    sparkline_7d       NUMERIC[]    NOT NULL DEFAULT '{}',
    fetched_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT price_snapshots_price_positive CHECK (price > 0)
);
