package com.group6.horizon.trade.dto;

import java.util.List;

/** docs/openapi.yaml TradePage. */
public record TradePage(List<TradeSummary> items, int page, int size, long totalItems) {}
