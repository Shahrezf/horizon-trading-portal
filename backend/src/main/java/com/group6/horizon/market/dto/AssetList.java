package com.group6.horizon.market.dto;

import java.util.List;

public record AssetList(List<AssetQuote> assets, Freshness freshness) {}
