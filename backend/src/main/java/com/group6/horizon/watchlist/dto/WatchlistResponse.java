package com.group6.horizon.watchlist.dto;

import java.util.List;

/** docs/openapi.yaml Watchlist: the tickers the user follows, in the order they were added. */
public record WatchlistResponse(List<String> symbols) {}
