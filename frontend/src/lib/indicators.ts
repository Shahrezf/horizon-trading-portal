/**
 * Chart indicators for the candle chart (F11 mockup). Display only: these use plain
 * numbers, never for money maths.
 */

export type IndicatorPoint = { time: number; value: number };
type Close = { time: number; close: number };

/** Simple moving average of the last `period` closes. */
export function sma(candles: Close[], period: number): IndicatorPoint[] {
  const out: IndicatorPoint[] = [];
  let sum = 0;
  for (let i = 0; i < candles.length; i++) {
    sum += candles[i].close;
    if (i >= period) sum -= candles[i - period].close;
    if (i >= period - 1)
      out.push({ time: candles[i].time, value: sum / period });
  }
  return out;
}

/** Exponential moving average, seeded with the SMA of the first `period` closes. */
export function ema(candles: Close[], period: number): IndicatorPoint[] {
  if (candles.length < period) return [];
  const k = 2 / (period + 1);
  let value =
    candles.slice(0, period).reduce((s, c) => s + c.close, 0) / period;
  const out: IndicatorPoint[] = [{ time: candles[period - 1].time, value }];
  for (let i = period; i < candles.length; i++) {
    value = candles[i].close * k + value * (1 - k);
    out.push({ time: candles[i].time, value });
  }
  return out;
}

/** Relative Strength Index with Wilder's smoothing (0 to 100). */
export function rsi(candles: Close[], period: number): IndicatorPoint[] {
  if (candles.length <= period) return [];
  let gain = 0;
  let loss = 0;
  for (let i = 1; i <= period; i++) {
    const d = candles[i].close - candles[i - 1].close;
    if (d >= 0) gain += d;
    else loss -= d;
  }
  gain /= period;
  loss /= period;
  const value = () => (loss === 0 ? 100 : 100 - 100 / (1 + gain / loss));
  const out: IndicatorPoint[] = [
    { time: candles[period].time, value: value() },
  ];
  for (let i = period + 1; i < candles.length; i++) {
    const d = candles[i].close - candles[i - 1].close;
    gain = (gain * (period - 1) + Math.max(d, 0)) / period;
    loss = (loss * (period - 1) + Math.max(-d, 0)) / period;
    out.push({ time: candles[i].time, value: value() });
  }
  return out;
}
