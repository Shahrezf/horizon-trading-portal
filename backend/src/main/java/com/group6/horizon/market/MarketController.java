package com.group6.horizon.market;

import com.group6.horizon.market.dto.AssetDetail;
import com.group6.horizon.market.dto.AssetList;
import com.group6.horizon.market.dto.OhlcSeries;
import com.group6.horizon.market.dto.PriceSeries;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Read-only market data for signed-in users (FR-05). HTTP only; rules live in MarketService. */
@RestController
@RequestMapping("/api/v1/market/assets")
public class MarketController {

  private final MarketService market;

  public MarketController(MarketService market) {
    this.market = market;
  }

  @GetMapping
  public AssetList listAssets() {
    return market.listAssets();
  }

  @GetMapping("/{symbol}")
  public AssetDetail getAsset(@PathVariable String symbol) {
    return market.getAsset(symbol);
  }

  /** About a point every 5 minutes over the last day, for the coin page's Live chart (F7). */
  @GetMapping("/{symbol}/series")
  public PriceSeries getAssetSeries(
      @PathVariable String symbol, @RequestParam(defaultValue = "1") int days) {
    return market.getSeries(symbol, days);
  }

  @GetMapping("/{symbol}/ohlc")
  public OhlcSeries getAssetOhlc(
      @PathVariable String symbol, @RequestParam(defaultValue = "7") int days) {
    return market.getOhlc(symbol, days);
  }
}
