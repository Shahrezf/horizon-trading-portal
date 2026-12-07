package com.group6.horizon.bank;

import com.group6.horizon.bank.AlpacaClient.AchRelationship;
import com.group6.horizon.bank.AlpacaClient.AlpacaException;
import com.group6.horizon.bank.AlpacaClient.Journal;
import com.group6.horizon.bank.AlpacaClient.TradingAccount;
import com.group6.horizon.bank.AlpacaClient.Transfer;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The Alpaca half of T11: open the brokerage account, link it to the Unit account over ACH, credit
 * deposits by cash journal from the firm account, and read cash. Each step saves what Alpaca
 * returned before the next one starts, so a retry after a failure resumes instead of opening a
 * second account.
 *
 * <p>Alpaca's error text is logged, never shown: the user gets 502 BROKER_ERROR and can retry.
 */
@Service
public class BrokerageService {

  private static final Logger log = LoggerFactory.getLogger(BrokerageService.class);

  private final AlpacaClient alpaca;
  private final BrokerageAccountRepository accounts;
  private final AlpacaProperties props;

  public BrokerageService(
      AlpacaClient alpaca, BrokerageAccountRepository accounts, AlpacaProperties props) {
    this.alpaca = alpaca;
    this.accounts = accounts;
    this.props = props;
  }

  public Optional<BrokerageAccount> find(UUID userId) {
    return accounts.findByUserId(userId);
  }

  /**
   * Opens the user's brokerage account, or refreshes the status of the one already open, and waits
   * briefly for the sandbox to make it ACTIVE with crypto enabled. Still settling → returned as is;
   * the caller reports PENDING and a later call picks it up.
   */
  public BrokerageAccount open(UUID userId, String clientIp) {
    BrokerageAccount saved = accounts.findByUserId(userId).orElse(null);
    if (saved != null && saved.active()) {
      return saved;
    }
    return call(
        () -> {
          AlpacaClient.Account account;
          if (saved == null) {
            account = createOrRecover(userId, clientIp);
          } else {
            account = alpaca.getAccount(saved.getAlpacaAccountId());
          }
          BrokerageAccount entity = saved != null ? saved : new BrokerageAccount(userId, account);
          entity.update(account);
          entity = accounts.save(entity);

          AlpacaClient.Account settled =
              Polling.until(
                  account,
                  () -> alpaca.getAccount(account.id()),
                  a -> a.active() || a.rejected(),
                  props.pollAttempts(),
                  props.pollInterval());
          if (settled.rejected()) {
            entity.update(settled);
            accounts.save(entity);
            throw new AlpacaException(0, "Alpaca rejected the account: " + settled.status(), null);
          }
          entity.update(settled);
          return accounts.save(entity);
        });
  }

  /**
   * Links the brokerage account to the Unit checking account. Safe to repeat: an existing
   * relationship is reused, and Alpaca allows only one active relationship per account.
   */
  public BrokerageAccount linkAch(
      BrokerageAccount account, String bankAccountNumber, String routingNumber) {
    if (account.achApproved()) {
      return account;
    }
    return call(
        () -> {
          String id = account.getAlpacaAccountId();
          AchRelationship relationship = currentRelationship(id).orElse(null);
          if (relationship == null) {
            try {
              relationship =
                  alpaca.createAchRelationship(
                      id, SandboxIdentity.OWNER_NAME, bankAccountNumber, routingNumber);
            } catch (AlpacaException e) {
              if (e.httpStatus() != 409) {
                throw e;
              }
              // Created by an earlier attempt that did not get to save it
              relationship =
                  currentRelationship(id)
                      .orElseThrow(() -> new AlpacaException(409, "ACH conflict", e));
            }
          }
          account.linkAch(relationship);
          accounts.save(account);

          AchRelationship settled =
              Polling.until(
                  relationship,
                  () -> currentRelationship(id).orElseThrow(),
                  r -> r.approved() || !r.usable(),
                  props.pollAttempts(),
                  props.pollInterval());
          account.linkAch(settled);
          return accounts.save(account);
        });
  }

  /**
   * Credits the wallet with a cash journal (JNLC) from the firm account, so the money can be traded
   * at once instead of waiting hours for ACH to clear. The deposit's idempotency key goes to
   * Alpaca, so calling this again for the same deposit returns the original journal. Returned as a
   * {@link Transfer} with ACH-style status (COMPLETE, REJECTED or QUEUED) so callers handle both
   * alike.
   */
  public Transfer deposit(BrokerageAccount account, BigDecimal amount, UUID idempotencyKey) {
    return call(
        () -> {
          if (!props.firmAccountConfigured()) {
            throw new AlpacaException(0, "ALPACA_FIRM_ACCOUNT_ID is not configured", null);
          }
          Journal journal =
              alpaca.createCashJournal(
                  props.firmAccountId(), account.getAlpacaAccountId(), amount, idempotencyKey);
          Journal settled =
              Polling.until(
                  journal,
                  () -> alpaca.getJournal(journal.id()),
                  j -> j.complete() || j.failed(),
                  props.pollAttempts(),
                  props.pollInterval());
          return asTransfer(settled);
        });
  }

  /**
   * Re-reads a deposit that was still settling. Deposits are journals now; a deposit made before
   * the switch holds an ACH transfer id, which Alpaca's journal lookup does not know (404), so it
   * is looked up as an incoming ACH transfer instead.
   */
  public Optional<Transfer> refreshTransfer(BrokerageAccount account, String transferId) {
    Optional<Transfer> transfer =
        call(
            () -> {
              try {
                return Optional.of(asTransfer(alpaca.getJournal(transferId)));
              } catch (AlpacaException e) {
                if (e.httpStatus() != 404 && e.httpStatus() != 422) {
                  throw e;
                }
                return alpaca.findTransfer(account.getAlpacaAccountId(), transferId);
              }
            });
    log.info(
        "Alpaca deposit {} is {}", transferId, transfer.map(Transfer::status).orElse("not listed"));
    return transfer;
  }

  private static Transfer asTransfer(Journal journal) {
    if (!journal.complete()) {
      log.info("Alpaca journal {} is {}", journal.id(), journal.status());
    }
    String status = journal.complete() ? "COMPLETE" : journal.failed() ? "REJECTED" : "QUEUED";
    return new Transfer(journal.id(), status, journal.amount());
  }

  public TradingAccount balances(BrokerageAccount account) {
    return call(() -> alpaca.getTradingAccount(account.getAlpacaAccountId()));
  }

  private AlpacaClient.Account createOrRecover(UUID userId, String clientIp) {
    try {
      return alpaca.createAccount(SandboxIdentity.alpacaAccount(userId, clientIp));
    } catch (AlpacaException e) {
      if (e.httpStatus() != 409) {
        throw e;
      }
      // The email is taken: an earlier attempt opened the account but never saved its id
      return alpaca
          .findAccountByEmail(SandboxIdentity.email(userId))
          .orElseThrow(() -> new AlpacaException(409, "Alpaca email conflict", e));
    }
  }

  private Optional<AchRelationship> currentRelationship(String accountId) {
    return alpaca.listAchRelationships(accountId).stream()
        .filter(AchRelationship::usable)
        .findFirst();
  }

  private <T> T call(java.util.function.Supplier<T> work) {
    try {
      return work.get();
    } catch (AlpacaException e) {
      log.warn("Alpaca sandbox call failed: {}", e.getMessage());
      throw brokerError();
    }
  }

  public static ApiException brokerError() {
    return new ApiException(
        HttpStatus.BAD_GATEWAY,
        ErrorCode.BROKER_ERROR,
        "The practice brokerage (Alpaca sandbox) is not responding. Please try again.");
  }
}
