package com.group6.horizon.bank;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.bank.UnitClient.Application;
import com.group6.horizon.bank.UnitClient.DepositAccount;
import com.group6.horizon.bank.UnitClient.UnitException;
import com.group6.horizon.bank.dto.LinkedAccountResponse;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.wallet.dto.WalletResponse;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Opens and links the user's two sandbox accounts (FR-02, TC007, TC031):
 *
 * <ol>
 *   <li>Unit application → customer
 *   <li>Unit checking account
 *   <li>Unit starting balance (sandbox simulation)
 *   <li>Alpaca brokerage account with crypto ({@link BrokerageService})
 *   <li>Alpaca ACH relationship to the Unit account (best effort: deposits are journaled, so the
 *       link is ACTIVE as soon as the Alpaca account is)
 * </ol>
 *
 * Each step saves its provider id before the next starts. A failure leaves the link PENDING and a
 * retry resumes at the step that failed, so nothing is opened twice.
 */
@Service
public class BankLinkService {

  public static final String INSTITUTION = "Unit Sandbox Bank";
  public static final String ACCOUNT_NAME = "Checking";

  private static final Logger log = LoggerFactory.getLogger(BankLinkService.class);

  /** The result of POST /bank/accounts. {@code created} is false when it was already linked. */
  public record LinkResult(LinkedAccountResponse account, boolean created) {}

  private final UnitClient unit;
  private final UnitProperties unitProps;
  private final BankAccountRepository banks;
  private final BrokerageService brokerage;
  private final UserLocks locks;
  private final AuditLogService audit;

  public BankLinkService(
      UnitClient unit,
      UnitProperties unitProps,
      BankAccountRepository banks,
      BrokerageService brokerage,
      UserLocks locks,
      AuditLogService audit) {
    this.unit = unit;
    this.unitProps = unitProps;
    this.banks = banks;
    this.brokerage = brokerage;
    this.locks = locks;
    this.audit = audit;
  }

  public List<LinkedAccountResponse> linkedAccounts(UUID userId) {
    return banks
        .findByUserId(userId)
        .map(b -> List.of(view(b, balanceOf(b), stalled(b))))
        .orElse(List.of());
  }

  /**
   * A PENDING link with no Alpaca account cannot finish in the background: the settler only resumes
   * links whose Alpaca account exists, because opening one needs the user's request. Such a link
   * was left behind by a failed attempt (before failures were recorded), so it is shown as FAILED
   * and the user can link again, which resumes from the last completed step.
   */
  private boolean stalled(BankAccount bank) {
    return bank.getStatus() == BankAccount.Status.PENDING
        && brokerage.find(bank.getUserId()).isEmpty();
  }

  /** The user's bank account if it belongs to them, for deposits. */
  public Optional<BankAccount> find(UUID userId, UUID bankAccountId) {
    return banks.findByUserId(userId).filter(b -> b.getId().equals(bankAccountId));
  }

  public LinkResult link(UUID userId, String clientIp) {
    return locks.withLock(
        userId,
        () -> {
          try {
            return linkLocked(userId, clientIp);
          } catch (ApiException e) {
            markFailed(userId);
            throw e;
          }
        });
  }

  /**
   * A provider failed part way. Record it so the user sees FAILED and can try again instead of
   * waiting on a PENDING link nothing will finish. Each step's provider id is already saved, so the
   * next attempt resumes where this one stopped. The settler only picks up PENDING links.
   */
  private void markFailed(UUID userId) {
    banks
        .findByUserId(userId)
        .filter(bank -> !bank.active())
        .ifPresent(
            bank -> {
              bank.setStatus(BankAccount.Status.FAILED);
              banks.save(bank);
            });
  }

  /**
   * Re-checks links waiting on Alpaca to approve the account, so a link finishes without the user
   * calling POST again. Only links whose Alpaca account already exists: opening one needs the
   * user's request (agreement IP).
   */
  public void settlePending() {
    for (BankAccount pending : banks.findByStatus(BankAccount.Status.PENDING)) {
      UUID userId = pending.getUserId();
      if (brokerage.find(userId).isEmpty()) {
        continue;
      }
      try {
        locks.withLock(userId, () -> linkLocked(userId, null));
      } catch (ApiException e) {
        log.warn("Could not settle bank link {}: {}", pending.getId(), e.getCode());
      }
    }
  }

  private LinkResult linkLocked(UUID userId, String clientIp) {
    BankAccount bank = banks.findByUserId(userId).orElse(null);
    if (bank != null && bank.active()) {
      return new LinkResult(view(bank, balanceOf(bank)), false);
    }
    if (bank == null) {
      bank = banks.save(new BankAccount(userId));
    } else if (bank.getStatus() == BankAccount.Status.FAILED) {
      bank.setStatus(BankAccount.Status.PENDING);
      bank = banks.save(bank);
    }

    DepositAccount unitAccount = openUnitAccount(bank, userId);

    BrokerageAccount broker = brokerage.open(userId, clientIp);
    if (broker.active() && !broker.achApproved()) {
      // Deposits are credited to Horizon's ledger at once, so the link does not wait ~2 minutes
      // for ACH approval or fail on it; readyForAch finishes it in the background
      try {
        broker =
            brokerage.linkAch(broker, unitAccount.accountNumber(), unitAccount.routingNumber());
      } catch (ApiException e) {
        log.warn("ACH relationship for {} not created: {}", userId, e.getCode());
      }
    }

    if (broker.active()) {
      bank.setStatus(BankAccount.Status.ACTIVE);
      bank = banks.save(bank);
      audit.record(
          AuditEvent.BANK_LINKED,
          userId,
          Map.of(
              "unitAccountId", bank.getUnitAccountId(),
              "alpacaAccountId", broker.getAlpacaAccountId()),
          clientIp);
    } else {
      log.info(
          "Bank link for {} still settling: alpaca={} crypto={}",
          userId,
          broker.getStatus(),
          broker.getCryptoStatus());
    }
    return new LinkResult(view(bank, unitAccount.available()), true);
  }

  /**
   * The user's brokerage account, with the ACH link to their Unit account finished if Alpaca has
   * approved it by now. Used by the deposit settler, which can only send ACH transfers over an
   * approved link. Empty if the user has no active link.
   */
  public Optional<BrokerageAccount> readyForAch(UUID userId) {
    BankAccount bank = banks.findByUserId(userId).filter(BankAccount::active).orElse(null);
    BrokerageAccount broker = brokerage.find(userId).filter(BrokerageAccount::active).orElse(null);
    if (bank == null || broker == null) {
      return Optional.empty();
    }
    if (!broker.achApproved()) {
      DepositAccount unitAccount = unitAccount(bank);
      broker = brokerage.linkAch(broker, unitAccount.accountNumber(), unitAccount.routingNumber());
    }
    return Optional.of(broker);
  }

  /** Steps 1 to 3. Returns the Unit account with its full number, which is used and not kept. */
  private DepositAccount openUnitAccount(BankAccount bank, UUID userId) {
    return unitCall(
        () -> {
          if (bank.getUnitCustomerId() == null) {
            Application app =
                bank.getUnitApplicationId() == null
                    ? unit.createApplication(userId)
                    : unit.getApplication(bank.getUnitApplicationId());
            bank.applicationSubmitted(app);
            banks.save(bank);
            if (!app.approved() && !app.denied()) {
              // Sandbox review states (PendingReview, AwaitingDocuments): approve it ourselves
              app = unit.approveInSandbox(app.id());
              if (app.customerId() == null) {
                app = unit.getApplication(app.id());
              }
            }
            if (!app.approved()) {
              throw new UnitException(0, "Unit application not approved: " + app.status(), null);
            }
            bank.applicationSubmitted(app);
            banks.save(bank);
          }

          DepositAccount account;
          if (bank.getUnitAccountId() == null) {
            account = unit.createCheckingAccount(bank.getUnitCustomerId(), userId);
            bank.accountOpened(account);
            banks.save(bank);
          } else {
            account = unit.getAccount(bank.getUnitAccountId());
          }

          if (bank.getStartingBalanceAt() == null && unitProps.startingBalance().signum() > 0) {
            unit.payInSandbox(account.id(), unitProps.startingBalance());
            bank.startingBalancePaid();
            banks.save(bank);
            account = unit.getAccount(account.id());
          }
          return account;
        });
  }

  /** Live available balance of the Unit account; 0.00 before the account exists. */
  public BigDecimal balanceOf(BankAccount bank) {
    if (bank.getUnitAccountId() == null) {
      return BigDecimal.ZERO;
    }
    return unitCall(() -> unit.getAccount(bank.getUnitAccountId()).available());
  }

  /** The Unit account with its full number, for the outgoing ACH to the wallet. */
  public DepositAccount unitAccount(BankAccount bank) {
    return unitCall(() -> unit.getAccount(bank.getUnitAccountId()));
  }

  /**
   * Sends {@code amount} out of the user's Unit account to their Alpaca account (deposit step 1).
   * The two sandboxes are not connected, so Unit is told the Alpaca account number and a fixed
   * sandbox routing number; Alpaca records its side separately. Same key → same Unit payment.
   */
  public UnitClient.Payment payToWallet(
      BankAccount bank, BrokerageAccount broker, BigDecimal amount, UUID idempotencyKey) {
    String to = broker.getAlpacaAccountNumber();
    if (to == null || !to.matches("^[0-9]{4,17}$")) {
      log.warn("Alpaca account {} has no usable account number", broker.getAlpacaAccountId());
      throw BrokerageService.brokerError();
    }
    return unitCall(
        () -> {
          UnitClient.Payment payment =
              unit.sendAch(
                  bank.getUnitAccountId(),
                  amount,
                  new UnitClient.Counterparty(
                      unitProps.walletRoutingNumber(), to, SandboxIdentity.OWNER_NAME),
                  idempotencyKey);
          if (payment.failed()) {
            throw new UnitException(0, "Unit payment " + payment.status(), null);
          }
          return payment;
        });
  }

  private static LinkedAccountResponse view(BankAccount bank, BigDecimal balance) {
    return view(bank, balance, false);
  }

  private static LinkedAccountResponse view(BankAccount bank, BigDecimal balance, boolean stalled) {
    return new LinkedAccountResponse(
        bank.getId(),
        INSTITUTION,
        ACCOUNT_NAME,
        bank.getAccountMask() == null ? "" : bank.getAccountMask(),
        WalletResponse.money(balance),
        stalled ? BankAccount.Status.FAILED.name() : bank.getStatus().name(),
        bank.getCreatedAt());
  }

  static <T> T unitCall(Supplier<T> work) {
    try {
      return work.get();
    } catch (UnitException e) {
      log.warn("Unit sandbox call failed: {}", e.getMessage());
      throw bankError();
    }
  }

  static ApiException bankError() {
    return new ApiException(
        HttpStatus.BAD_GATEWAY,
        ErrorCode.BANK_PROVIDER_ERROR,
        "The practice bank (Unit sandbox) is not responding. Please try again.");
  }
}
