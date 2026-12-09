import { describe, expect, it, vi } from "vitest";
import {
  changesData,
  notifyDataChanged,
  subscribeDataChanged,
} from "./data-changed";

describe("changesData", () => {
  it("counts trades, deposits and watchlist edits as changes", () => {
    expect(changesData("POST", "/trades")).toBe(true);
    expect(changesData("POST", "/trades/convert")).toBe(true);
    expect(changesData("POST", "/wallet/deposits")).toBe(true);
    expect(changesData("PUT", "/watchlist/BTC")).toBe(true);
    expect(changesData("delete", "/watchlist/BTC")).toBe(true);
    expect(changesData("PATCH", "/auth/me")).toBe(true);
  });

  it("ignores reads, previews and sign-in calls", () => {
    expect(changesData("GET", "/portfolio")).toBe(false);
    expect(changesData("POST", "/trades/preview")).toBe(false);
    expect(changesData("POST", "/trades/convert/preview")).toBe(false);
    expect(changesData("POST", "/auth/login")).toBe(false);
    expect(changesData("POST", "/auth/refresh")).toBe(false);
  });
});

describe("subscribeDataChanged", () => {
  it("calls listeners until they unsubscribe", () => {
    const listener = vi.fn();
    const unsubscribe = subscribeDataChanged(listener);
    notifyDataChanged();
    unsubscribe();
    notifyDataChanged();
    expect(listener).toHaveBeenCalledTimes(1);
  });
});
