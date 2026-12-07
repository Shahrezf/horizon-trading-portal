package com.group6.horizon.wallet;

import com.group6.horizon.bank.BankLinkService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Finishes the Alpaca side of bank links and deposits in the background (T11). Users never wait on
 * it: links are usable once both accounts are open, and deposits are credited to Horizon's ledger
 * at once. This sends each deposit's ACH transfer once Alpaca approves the ACH link (about 2
 * minutes in the sandbox) and follows it until it clears, reversing the credit if Alpaca refuses
 * it. Runs only while the backend is awake (Render's free plan sleeps when idle); the next wake-up
 * picks pending work up again.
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
