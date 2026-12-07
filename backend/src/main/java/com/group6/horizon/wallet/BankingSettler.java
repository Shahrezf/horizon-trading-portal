package com.group6.horizon.wallet;

import com.group6.horizon.bank.BankLinkService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Finishes bank links and deposits the sandboxes are still settling (T11). Alpaca approves ACH
 * links in about 2 minutes and clears ACH deposits in batches, minutes later, so without this a
 * user who left the page would stay PENDING. Runs only while the backend is awake (Render's free
 * plan sleeps when idle); the next request or wake-up picks pending work up again.
 */
@Component
@ConditionalOnProperty(
    name = "app.banking.settle-enabled",
    havingValue = "true",
    matchIfMissing = true)
class BankingSettler {

  private final BankLinkService links;
  private final DepositService deposits;

  BankingSettler(BankLinkService links, DepositService deposits) {
    this.links = links;
    this.deposits = deposits;
  }

  @Scheduled(
      initialDelayString = "${app.banking.settle-every-ms:60000}",
      fixedDelayString = "${app.banking.settle-every-ms:60000}")
  void settle() {
    links.settlePending();
    deposits.settlePending();
  }
}
