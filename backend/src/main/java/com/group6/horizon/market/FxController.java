package com.group6.horizon.market;

import com.group6.horizon.market.dto.FxRate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The USD to CAD rate for showing amounts in CAD (G9). Needs a session, like market data. */
@RestController
public class FxController {

  private final MarketService market;

  public FxController(MarketService market) {
    this.market = market;
  }

  @GetMapping("/api/v1/market/fx")
  public FxRate getFxRate() {
    return market.fxRate();
  }
}
