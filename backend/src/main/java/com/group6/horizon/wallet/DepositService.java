package com.group6.horizon.wallet;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.bank.AlpacaClient.Transfer;
import com.group6.horizon.bank.BankAccount;
import com.group6.horizon.bank.BankLinkService;
import com.group6.horizon.bank.BrokerageAccount;
import com.group6.horizon.bank.BrokerageService;
import com.group6.horizon.bank.UserLocks;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.wallet.dto.DepositRequest;
import com.group6.horizon.wallet.dto.DepositResponse;
import com.group6.horizon.wallet.dto.WalletResponse;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Funds the practice wallet (FR-03, TC008, TC009): ACH out of the user's Unit account, then a cash
 * journal (JNLC) from the firm account into their Alpaca account, which the sandbox executes at
 * once so the money can be traded straight away. (The two sandboxes are not connected, so the Unit
 * payment never actually reaches Alpaca; the journal stands in for its arrival.)
 *
 * <p>The client's Idempotency-Key is the deposit's identity. The same key and body return the
 * original deposit (200), the same key with another body is refused (409). The key also goes to
 * Unit and Alpaca, and the Unit payment id is saved before Alpaca is called, so a retry never takes
 * money out of Unit twice. If Alpaca fails after Unit paid, the deposit is FAILED and the same key
 * retries only the Alpaca step. Reversing the Unit payment is out of scope for v1.
 */
@Service
public class DepositService {

  private static final Logger log = LoggerFactory.getLogger(DepositService.class);

  /** The result of POST /wallet/deposits. {@code created} is false for a replayed key. */
  public record DepositResult(DepositResponse deposit, boolean created) {}

  private final DepositRepository deposits;
  private final BankLinkService banks;
  private final BrokerageService brokerage;
  private final UserLocks locks;
  private final AuditLogService audit;

  public DepositService(
      DepositRepository deposits,
      BankLinkService banks,
      BrokerageService brokerage,
      UserLocks locks,
      AuditLogService audit) {
    this.deposits = deposits;
    this.banks = banks;
    this.brokerage = brokerage;
    this.locks = locks;
    this.audit = audit;
  }

  public DepositResult fund(
      UUID userId, UUID idempotencyKey, DepositRequest request, String clientIp) {
    return locks.withLock(userId, () -> fundLocked(userId, idempotencyKey, request, clientIp));
  }

  private DepositResult fundLocked(
      UUID userId, UUID idempotencyKey, DepositRequest request, String clientIp) {
    String hash = requestHash(request);
    Deposit existing = deposits.findByUserIdAndIdempotencyKey(userId, idempotencyKey).orElse(null);
    if (existing != null) {
      if (!existing.getRequestHash().equals(hash)) {
        throw new ApiException(
            HttpStatus.CONFLICT,
            ErrorCode.IDEMPOTENCY_KEY_REUSED,
            "This deposit key was already used for a different deposit.");
      }
      if (existing.getStatus() == Deposit.Status.COMPLETED) {
        return new DepositResult(view(existing), false);
      }
    }

    BankAccount bank =
        banks
            .find(userId, request.linkedAccountId())
            .filter(BankAccount::active)
            .orElseThrow(DepositService::noAccount);
    BrokerageAccount broker =
        brokerage
            .find(userId)
            .filter(BrokerageAccount::active)
            .orElseThrow(DepositService::noAccount);

    Deposit deposit = existing;
    if (deposit == null) {
      if (banks.balanceOf(bank).compareTo(request.amount()) < 0) {
        throw ApiException.invalidField("amount", "That is more than your bank balance.");
      }
      deposit =
          deposits.save(new Deposit(userId, bank.getId(), request.amount(), idempotencyKey, hash));
    } else {
      deposit.pending();
    }

    // Step 1: Unit. A failure here leaves no money moved, so no deposit is kept
    if (deposit.getUnitPaymentId() == null) {
      try {
        deposit.unitPaid(banks.payToWallet(bank, broker, deposit.getAmount(), idempotencyKey).id());
      } catch (ApiException e) {
        if (existing == null) {
          deposits.delete(deposit);
        } else {
          deposit.failed(e.getCode().name());
          deposits.save(deposit);
        }
        throw e;
      }
      deposit = deposits.save(deposit);
    }

    // Step 2: Alpaca
    Deposit saved = settleAtAlpaca(deposit, broker, clientIp);
    return new DepositResult(view(saved, broker), existing == null);
  }

  /**
   * Re-checks deposits whose Alpaca transfer was still clearing. The sandbox takes several minutes
   * (seen QUEUED → SENT_TO_CLEARING), so this runs in the background ({@link BankingSettler}) and
   * the deposit completes even if the user has left the page.
   */
  public void settlePending() {
    for (Deposit pending :
        deposits.findByStatusAndAlpacaTransferIdIsNotNull(Deposit.Status.PENDING)) {
      try {
        locks.withLock(
            pending.getUserId(),
            () -> {
              Deposit current = deposits.findById(pending.getId()).orElse(null);
              if (current == null || current.getStatus() != Deposit.Status.PENDING) {
                return null;
              }
              brokerage
                  .find(current.getUserId())
                  .ifPresent(broker -> settleAtAlpaca(current, broker, null));
              return null;
            });
      } catch (ApiException e) {
        log.warn("Could not settle deposit {}: {}", pending.getId(), e.getCode());
      }
    }
  }

  /** Step 2: send (or re-check) the Alpaca transfer and record the outcome. */
  private Deposit settleAtAlpaca(Deposit current, BrokerageAccount broker, String clientIp) {
    UUID idempotencyKey = current.getIdempotencyKey();
    Transfer transfer;
    try {
      transfer =
          current.getAlpacaTransferId() == null
              ? brokerage.deposit(broker, current.getAmount(), idempotencyKey)
              : brokerage
                  .refreshTransfer(broker, current.getAlpacaTransferId())
                  .orElseGet(() -> brokerage.deposit(broker, current.getAmount(), idempotencyKey));
    } catch (ApiException e) {
      fail(current, e.getCode(), clientIp);
      throw e;
    }
    current.alpacaTransfer(transfer.id());
    if (transfer.failed()) {
      fail(current, ErrorCode.BROKER_ERROR, clientIp);
      throw BrokerageService.brokerError();
    }
    if (transfer.complete()) {
      current.completed(null);
      deposits.save(current);
      audit.record(
          AuditEvent.DEPOSIT_COMPLETED,
          current.getUserId(),
          Map.of("depositId", current.getId(), "amount", current.getAmount().toPlainString()),
          clientIp);
      // Saved as COMPLETED first: if reading the balance fails, a replay still finds it done
      current.completed(brokerage.balances(broker).cash());
    }
    return deposits.save(current);
  }

  private void fail(Deposit deposit, ErrorCode code, String clientIp) {
    deposit.failed(code.name());
    deposits.save(deposit);
    audit.record(
        AuditEvent.DEPOSIT_FAILED,
        deposit.getUserId(),
        Map.of("depositId", deposit.getId(), "code", code.name()),
        clientIp);
  }

  private DepositResponse view(Deposit d) {
    return view(d, null);
  }

  /** Cash is the balance saved when the deposit completed, or read live while it is pending. */
  private DepositResponse view(Deposit d, BrokerageAccount broker) {
    BigDecimal cash = d.getCashBalanceAfter();
    if (cash == null) {
      cash =
          broker != null
              ? brokerage.balances(broker).cash()
              : brokerage.find(d.getUserId()).map(b -> brokerage.balances(b).cash()).orElseThrow();
    }
    return new DepositResponse(
        d.getId(),
        d.getBankAccountId(),
        WalletResponse.money(d.getAmount()),
        d.getStatus().name(),
        WalletResponse.money(cash),
        d.getCreatedAt());
  }

  /** Same account and same amount (500 and 500.00 are the same) → same hash. */
  static String requestHash(DepositRequest request) {
    String canonical =
        request.linkedAccountId() + "|" + request.amount().stripTrailingZeros().toPlainString();
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(digest);
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  static ApiException noAccount() {
    return new ApiException(
        HttpStatus.NOT_FOUND,
        ErrorCode.ACCOUNT_NOT_FOUND,
        "That bank account was not found or is not linked yet.");
  }
}
