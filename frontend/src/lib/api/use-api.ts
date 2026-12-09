"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { api, ApiError } from "./client";
import { subscribeDataChanged } from "./data-changed";

export type ApiState<T> = {
  data: T | undefined;
  error: ApiError | undefined;
  /** True only until the first response; refreshes keep showing the last data. */
  loading: boolean;
  reload: () => void;
};

/**
 * GET a backend path through client.ts and keep the result. With `refreshMs` it polls
 * while the tab is visible. It also reloads after any successful write (data-changed.ts).
 * Pass `null` to skip the request. The backend caches market data for every user, so
 * polling does not reach CoinGecko more often.
 */
export function useApi<T>(
  path: string | null,
  { refreshMs }: { refreshMs?: number } = {},
): ApiState<T> {
  const [data, setData] = useState<T>();
  const [error, setError] = useState<ApiError>();
  const [loadedPath, setLoadedPath] = useState<string | null>(null);
  const [tick, setTick] = useState(0);
  const latest = useRef(path);

  useEffect(() => {
    latest.current = path;
    if (!path) return;
    let cancelled = false;
    api
      .get<T>(path)
      .then((body) => {
        if (cancelled || latest.current !== path) return;
        setData(body);
        setError(undefined);
        setLoadedPath(path);
      })
      .catch((e: unknown) => {
        if (cancelled) return;
        setError(
          e instanceof ApiError
            ? e
            : new ApiError(
                0,
                "Could not reach the server. Check your connection.",
              ),
        );
        setLoadedPath(path);
      });
    return () => {
      cancelled = true;
    };
  }, [path, tick]);

  useEffect(() => {
    if (!refreshMs || !path) return;
    const id = window.setInterval(() => {
      if (document.visibilityState === "visible") setTick((t) => t + 1);
    }, refreshMs);
    return () => window.clearInterval(id);
  }, [refreshMs, path]);

  // A trade, deposit or other change elsewhere on the page reloads this too (T21)
  useEffect(() => {
    if (!path) return;
    return subscribeDataChanged(() => setTick((t) => t + 1));
  }, [path]);

  const reload = useCallback(() => setTick((t) => t + 1), []);

  return {
    data: loadedPath === path ? data : undefined,
    error: loadedPath === path ? error : undefined,
    loading: Boolean(path) && loadedPath !== path,
    reload,
  };
}
