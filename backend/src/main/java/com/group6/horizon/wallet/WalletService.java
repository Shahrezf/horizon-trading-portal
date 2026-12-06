package com.group6.horizon.wallet;

import com.group6.horizon.bank.AlpacaClient.TradingAccount;
import com.group6.horizon.bank.BrokerageAccount;
import com.group6.horizon.bank.BrokerageService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.wallet.dto.WalletResponse;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** The practice wallet: cash and buying power, read live from the Alpaca sandbox (FR-03). */
@Service
public class WalletService {

  private final BrokerageService brokerage;

  public WalletService(BrokerageService brokerage) {
    this.brokerage = brokerage;
  }

  public WalletResponse wallet(UUID userId) {
    BrokerageAccount account = brokerage.find(userId).orElseThrow(WalletService::noWallet);
    TradingAccount balances = brokerage.balances(account);
    return WalletResponse.of(balances.cash(), balances.buyingPower());
  }

  static ApiException noWallet() {
    return new ApiException(
        HttpStatus.NOT_FOUND,
        ErrorCode.ACCOUNT_NOT_FOUND,
        "Link a bank account to open your wallet.");
  }
}
