"use client";

import { useEffect, useRef, useState } from "react";
import {
  CandlestickSeries,
  ColorType,
  CrosshairMode,
  HistogramSeries,
  LineSeries,
  createChart,
  type IChartApi,
  type ISeriesApi,
  type UTCTimestamp,
} from "lightweight-charts";
import { Button } from "@/components/ui/button";
import { ema, rsi, sma } from "@/lib/indicators";
import { cn } from "@/lib/utils";

/*
 * F11 MOCKUP. Candles from Kraken's public market data, drawn with TradingView
 * Lightweight Charts. For the local preview the browser talks to Kraken directly; the
 * real version would go through a backend relay (the backend is the only gateway to
 * external APIs). Display only: trades still fill at Horizon's CoinGecko price.
 */

const KRAKEN_REST = "https://api.kraken.com/0/public/OHLC";
const KRAKEN_WS = "wss://ws.kraken.com/v2";

const TIMEFRAMES = [
  { label: "1m", minutes: 1 },
  { label: "5m", minutes: 5 },
  { label: "15m", minutes: 15 },
  { label: "30m", minutes: 30 },
  { label: "1h", minutes: 60 },
  { label: "4h", minutes: 240 },
  { label: "1D", minutes: 1440 },
] as const;

type Candle = {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
  volume: number;
};
type Status = "loading" | "live" | "reconnecting" | "error";
type Indicators = { sma: boolean; ema: boolean; rsi: boolean };

const SMA_COLOR = "#f59e0b";
const EMA_COLOR = "#a855f7";
const RSI_COLOR = "#38bdf8";

export function CandleChart({ symbol }: { symbol: string }) {
  const pair = `${symbol}/USD`;
  const [minutes, setMinutes] = useState<number>(15);
  const [indicators, setIndicators] = useState<Indicators>({
    sma: false,
    ema: false,
    rsi: false,
  });
  const [status, setStatus] = useState<Status>("loading");
  const [shown, setShown] = useState<Candle | null>(null);

  const containerRef = useRef<HTMLDivElement>(null);
  const chartRef = useRef<IChartApi | null>(null);
  const candleRef = useRef<ISeriesApi<"Candlestick"> | null>(null);
  const volumeRef = useRef<ISeriesApi<"Histogram"> | null>(null);
  const smaRef = useRef<ISeriesApi<"Line"> | null>(null);
  const emaRef = useRef<ISeriesApi<"Line"> | null>(null);
  const rsiRef = useRef<ISeriesApi<"Line"> | null>(null);
  const candlesRef = useRef<Candle[]>([]);
  const indicatorsRef = useRef(indicators);
  const hoveringRef = useRef(false);

  // Create the chart once, and recolour it when the light/dark theme changes
  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;
    const chart = createChart(el, {
      autoSize: true,
      layout: { background: { type: ColorType.Solid, color: "transparent" } },
      crosshair: { mode: CrosshairMode.Normal },
      timeScale: { timeVisible: true, secondsVisible: false },
      rightPriceScale: { scaleMargins: { top: 0.08, bottom: 0.25 } },
    });
    const candles = chart.addSeries(CandlestickSeries, {
      borderVisible: false,
      priceLineStyle: 2,
    });
    const volume = chart.addSeries(HistogramSeries, {
      priceScaleId: "",
      priceFormat: { type: "volume" },
      lastValueVisible: false,
      priceLineVisible: false,
    });
    volume.priceScale().applyOptions({ scaleMargins: { top: 0.8, bottom: 0 } });
    chartRef.current = chart;
    candleRef.current = candles;
    volumeRef.current = volume;

    chart.subscribeCrosshairMove((param) => {
      const bar = param.time
        ? candlesRef.current.find((c) => c.time === param.time)
        : undefined;
      hoveringRef.current = Boolean(bar);
      setShown(bar ?? candlesRef.current.at(-1) ?? null);
    });

    const applyTheme = () => {
      const gain = cssColor("--gain");
      const loss = cssColor("--loss");
      const text = cssColor("--muted-foreground");
      const grid = cssColor("--border");
      chart.applyOptions({
        layout: { textColor: text, attributionLogo: true },
        grid: { vertLines: { color: grid }, horzLines: { color: grid } },
        rightPriceScale: { borderColor: grid },
        timeScale: { borderColor: grid },
      });
      candles.applyOptions({
        upColor: gain,
        downColor: loss,
        wickUpColor: gain,
        wickDownColor: loss,
      });
      volumeRef.current?.setData(volumeData(candlesRef.current));
    };
    applyTheme();
    const observer = new MutationObserver(applyTheme);
    observer.observe(document.documentElement, {
      attributes: true,
      attributeFilter: ["class"],
    });

    return () => {
      observer.disconnect();
      chart.remove();
      chartRef.current = null;
      candleRef.current = null;
      volumeRef.current = null;
      smaRef.current = emaRef.current = rsiRef.current = null;
    };
  }, []);

  // Load history from Kraken REST, then follow live candles on the WebSocket
  useEffect(() => {
    let disposed = false;
    let ws: WebSocket | null = null;
    let retry: ReturnType<typeof setTimeout> | undefined;
    const abort = new AbortController();
    // Status and the OHLC readout are reset by changeTimeframe; a new coin remounts
    candlesRef.current = [];

    const connect = () => {
      ws = new WebSocket(KRAKEN_WS);
      ws.onopen = () =>
        ws?.send(
          JSON.stringify({
            method: "subscribe",
            params: {
              channel: "ohlc",
              symbol: [pair],
              interval: minutes,
              snapshot: false,
            },
          }),
        );
      ws.onmessage = (event) => {
        const msg = JSON.parse(String(event.data));
        // Live once Kraken confirms the subscription; quiet coins can go minutes without a trade
        if (msg.method === "subscribe") {
          setStatus(msg.success ? "live" : "error");
          return;
        }
        if (msg.channel !== "ohlc" || !Array.isArray(msg.data)) return;
        setStatus("live");
        for (const d of msg.data) {
          if (d.symbol !== pair) continue;
          upsert({
            time: Math.floor(Date.parse(d.interval_begin) / 1000),
            open: Number(d.open),
            high: Number(d.high),
            low: Number(d.low),
            close: Number(d.close),
            volume: Number(d.volume),
          });
        }
      };
      ws.onclose = () => {
        if (disposed) return;
        setStatus("reconnecting");
        retry = setTimeout(connect, 3000);
      };
    };

    const upsert = (c: Candle) => {
      const list = candlesRef.current;
      const last = list.at(-1);
      if (!Number.isFinite(c.time) || (last && c.time < last.time)) return;
      if (last && c.time === last.time) list[list.length - 1] = c;
      else list.push(c);
      candleRef.current?.update(toBar(c));
      volumeRef.current?.update(toVolume(c));
      drawIndicators();
      if (!hoveringRef.current) setShown(c);
    };

    fetch(
      `${KRAKEN_REST}?pair=${encodeURIComponent(pair)}&interval=${minutes}`,
      {
        signal: abort.signal,
      },
    )
      .then((r) => r.json())
      .then((body) => {
        if (disposed) return;
        const rows: unknown[][] = body?.result?.[pair] ?? [];
        if (body?.error?.length || rows.length === 0)
          throw new Error("no data");
        const list = rows.map((r) => ({
          time: Number(r[0]),
          open: Number(r[1]),
          high: Number(r[2]),
          low: Number(r[3]),
          close: Number(r[4]),
          volume: Number(r[6]),
        }));
        candlesRef.current = list;
        const last = list.at(-1)!;
        candleRef.current?.applyOptions({
          priceFormat: priceFormat(last.close),
        });
        candleRef.current?.setData(list.map(toBar));
        volumeRef.current?.setData(volumeData(list));
        drawIndicators();
        showLatest();
        setShown(last);
        connect();
      })
      .catch(() => {
        if (!disposed && !abort.signal.aborted) setStatus("error");
      });

    return () => {
      disposed = true;
      abort.abort();
      clearTimeout(retry);
      ws?.close();
    };
  }, [pair, minutes]);

  // Indicator toggles
  useEffect(() => {
    indicatorsRef.current = indicators;
    drawIndicators();
  }, [indicators]);

  function drawIndicators() {
    const chart = chartRef.current;
    if (!chart) return;
    const on = indicatorsRef.current;
    const list = candlesRef.current;

    smaRef.current = syncLine(chart, smaRef.current, on.sma, SMA_COLOR, 0);
    smaRef.current?.setData(asLine(sma(list, 20)));
    emaRef.current = syncLine(chart, emaRef.current, on.ema, EMA_COLOR, 0);
    emaRef.current?.setData(asLine(ema(list, 20)));

    const hadRsi = rsiRef.current !== null;
    rsiRef.current = syncLine(chart, rsiRef.current, on.rsi, RSI_COLOR, 1);
    if (rsiRef.current) {
      rsiRef.current.setData(asLine(rsi(list, 14)));
      if (!hadRsi) {
        rsiRef.current.applyOptions({
          priceFormat: { type: "price", precision: 1, minMove: 0.1 },
        });
        rsiRef.current.createPriceLine({
          price: 70,
          color: "#888",
          lineStyle: 2,
          axisLabelVisible: false,
        });
        rsiRef.current.createPriceLine({
          price: 30,
          color: "#888",
          lineStyle: 2,
          axisLabelVisible: false,
        });
        chart.panes()[1]?.setHeight(110);
      }
    } else if (hadRsi && chart.panes().length > 1) {
      chart.removePane(1);
    }
  }

  function changeTimeframe(next: number) {
    if (next === minutes) return;
    setStatus("loading");
    setShown(null);
    setMinutes(next);
  }

  function showLatest() {
    const n = candlesRef.current.length;
    chartRef.current
      ?.timeScale()
      .setVisibleLogicalRange({ from: n - 120, to: n + 4 });
  }

  const tf = TIMEFRAMES.find((t) => t.minutes === minutes)?.label ?? "";
  const dp = shown ? priceFormat(shown.close).precision : 2;

  return (
    <div className="flex flex-col gap-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div
          role="group"
          aria-label="Timeframe"
          className="flex flex-wrap gap-1"
        >
          {TIMEFRAMES.map((t) => (
            <Button
              key={t.minutes}
              size="sm"
              variant={t.minutes === minutes ? "secondary" : "ghost"}
              aria-pressed={t.minutes === minutes}
              onClick={() => changeTimeframe(t.minutes)}
            >
              {t.label}
            </Button>
          ))}
        </div>
        <span className="text-xs text-muted-foreground">
          {pair} · {tf} · UTC · <StatusText status={status} />
        </span>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="figure flex flex-wrap gap-x-3 text-xs text-muted-foreground">
          {shown ? (
            <>
              <span>
                O <b className="text-foreground">{shown.open.toFixed(dp)}</b>
              </span>
              <span>
                H <b className="text-foreground">{shown.high.toFixed(dp)}</b>
              </span>
              <span>
                L <b className="text-foreground">{shown.low.toFixed(dp)}</b>
              </span>
              <span>
                C <b className="text-foreground">{shown.close.toFixed(dp)}</b>
              </span>
              <span>
                Vol <b className="text-foreground">{shown.volume.toFixed(2)}</b>
              </span>
            </>
          ) : (
            <span>Loading candles…</span>
          )}
        </div>
        <div className="flex flex-wrap gap-1">
          {(
            [
              ["sma", "SMA 20", SMA_COLOR],
              ["ema", "EMA 20", EMA_COLOR],
              ["rsi", "RSI 14", RSI_COLOR],
            ] as const
          ).map(([key, label, color]) => (
            <Button
              key={key}
              size="sm"
              variant="outline"
              aria-pressed={indicators[key]}
              className={cn(indicators[key] && "bg-accent")}
              onClick={() => setIndicators((s) => ({ ...s, [key]: !s[key] }))}
            >
              {indicators[key] && (
                <span
                  aria-hidden
                  className="size-2 rounded-full"
                  style={{ background: color }}
                />
              )}
              {label}
            </Button>
          ))}
          <Button
            size="sm"
            variant="outline"
            onClick={() => chartRef.current?.timeScale().fitContent()}
          >
            Fit history
          </Button>
          <Button size="sm" variant="outline" onClick={showLatest}>
            Latest
          </Button>
        </div>
      </div>

      <div className="relative h-[26rem]">
        <div ref={containerRef} className="absolute inset-0" />
        {status === "error" && (
          <p className="absolute inset-0 grid place-items-center text-sm text-muted-foreground">
            Couldn&apos;t load Kraken candles for {pair}.
          </p>
        )}
      </div>

      <p className="text-xs text-muted-foreground">
        Market data from Kraken. Trades fill at Horizon&apos;s quoted price,
        which can differ slightly. Practice mode, not financial advice.
      </p>
    </div>
  );
}

function StatusText({ status }: { status: Status }) {
  if (status === "live") return <span className="text-gain">Live</span>;
  if (status === "reconnecting") return <span>Reconnecting…</span>;
  if (status === "error") return <span className="text-loss">Unavailable</span>;
  return <span>Loading…</span>;
}

function syncLine(
  chart: IChartApi,
  series: ISeriesApi<"Line"> | null,
  on: boolean,
  color: string,
  pane: number,
): ISeriesApi<"Line"> | null {
  if (on && !series) {
    return chart.addSeries(
      LineSeries,
      {
        color,
        lineWidth: 2,
        priceLineVisible: false,
        lastValueVisible: false,
        crosshairMarkerVisible: false,
      },
      pane,
    );
  }
  if (!on && series) {
    chart.removeSeries(series);
    return null;
  }
  return series;
}

const toBar = (c: Candle) => ({
  time: c.time as UTCTimestamp,
  open: c.open,
  high: c.high,
  low: c.low,
  close: c.close,
});

const toVolume = (c: Candle) => ({
  time: c.time as UTCTimestamp,
  value: c.volume,
  color:
    c.close >= c.open
      ? withAlpha(cssColor("--gain"), 0.4)
      : withAlpha(cssColor("--loss"), 0.4),
});

function volumeData(list: Candle[]) {
  const up = withAlpha(cssColor("--gain"), 0.4);
  const down = withAlpha(cssColor("--loss"), 0.4);
  return list.map((c) => ({
    time: c.time as UTCTimestamp,
    value: c.volume,
    color: c.close >= c.open ? up : down,
  }));
}

const asLine = (points: { time: number; value: number }[]) =>
  points.map((p) => ({ time: p.time as UTCTimestamp, value: p.value }));

function priceFormat(price: number) {
  const precision = price >= 100 ? 2 : price >= 1 ? 4 : 6;
  return { type: "price" as const, precision, minMove: 10 ** -precision };
}

/** Resolves a theme colour (oklch in our CSS) to rgba, which the canvas chart needs. */
function cssColor(name: string): string {
  const value = getComputedStyle(document.documentElement)
    .getPropertyValue(name)
    .trim();
  const ctx = document.createElement("canvas").getContext("2d");
  if (!ctx || !value) return "#888888";
  ctx.fillStyle = value;
  ctx.fillRect(0, 0, 1, 1);
  const [r, g, b, a] = ctx.getImageData(0, 0, 1, 1).data;
  return `rgba(${r}, ${g}, ${b}, ${(a / 255).toFixed(2)})`;
}

function withAlpha(rgba: string, alpha: number): string {
  return rgba.replace(/[\d.]+\)$/, `${alpha})`);
}
