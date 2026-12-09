# ADR 0002: Candle chart preview reads Kraken from the browser

Status: accepted for now (F11 preview), to be replaced by a backend relay

## Context

F11 adds a Candles view to the coin page: TradingView Lightweight Charts 5.3.0 drawing Kraken
OHLC candles, with a Line/Candles toggle. The project rule is that the backend is the only
gateway to external APIs and the frontend calls only `/api/v1` through `client.ts`.

## Decision

For the preview, the browser reads Kraken's public market data directly:

- History: `GET https://api.kraken.com/0/public/OHLC` (Kraken allows our origins by CORS)
- Live: `wss://ws.kraken.com/v2`, channel `ohlc`

This is the only exception to the gateway rule. It is acceptable because:

- The data is public and anonymous. No cookie, token or user data goes to Kraken.
- It is display only. Trades still fill at Horizon's CoinGecko price through the backend, and the
  chart says so.
- The Candles view is labelled "Preview" and Line stays the default.

## Consequences

- Each visitor opens their own Kraken connection. If Kraken is down or blocked, the Candles view
  shows "Unavailable" and the Line chart still works.
- Kraken and CoinGecko prices differ slightly.
- If a Content-Security-Policy is added later, it must allow `api.kraken.com` and `ws.kraken.com`
  in `connect-src` while this exception stands.

## Follow-up

Replace the direct calls with a backend relay: Spring holds one Kraken connection, serves history
and streams candles on a same-origin `/api/v1` endpoint (in `openapi.yaml`), with a short cache for
Kraken outages. Then remove the "Preview" label and this exception.
