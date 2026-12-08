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
import com.group6.horizon.market.Fx;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.wallet.dto.DepositRequest;
import com.group6.horizon.wallet.dto.DepositResponse;
import com.group6.horizon.wallet.dto.WalletResponse;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Funds the practice wallet (FR-03, TC008, TC009). The money comes out of the user's Unit account
 * by ACH, and as soon as Unit accepts the debit it is credited to Horizon's own ledger ({@link
 * Ledger}), so the user can trade straight away. The matching Alpaca ACH transfer is sent and
 * tracked in the background ({@link BankingSettler}); if Alpaca refuses it, the credit is reversed.
 * (The two sandboxes are not connected, so the Unit payment never actually reaches Alpaca; the
 * Alpaca transfer stands in for its arrival.)
 *
 * <p>The client's Idempotency-Key is the deposit's identity. The same key and body return the
 * original deposit (200), the same key with another body is refused (409). The key also goes to
 * Unit and Alpaca, and the Unit payment id is saved before anything else happens, so a retry never
 * takes money out of Unit twice. Reversing the Unit payment is out of scope for v1.
 */
@Service
public class DepositService {

  private static final Logger log = LoggerFactory.getLogger(DepositService.class);

  private static final EnumSet<Deposit.Settlement> UNSETTLED =
      EnumSet.of(Deposit.Settlement.WAITING, Deposit.Settlement.SENT);

  /** The result of POST /wallet/deposits. {@code created} is false for a replayed key. */
  public record DepositResult(DepositResponse deposit, boolean created) {}

  private final DepositRepository deposits;
  private final Ledger ledger;
  private final BankLinkService banks;
  private final BrokerageService brokerage;
  private final UserLocks locks;
  private final AuditLogService audit;
  private final MarketService market;

  public DepositService(
      DepositRepository deposits,
      Ledger ledger,
      BankLinkService banks,
      BrokerageService brokerage,
      UserLocks locks,
      AuditLogService audit,
      MarketService market) {
    this.deposits = deposits;
    this.ledger = ledger;
    this.banks = banks;
    this.brokerage = brokerage;
    this.locks = locks;
    this.audit = audit;
    this.market = market;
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
      // Credited, or credited and then reversed by Alpaca: either way it is final
      if (existing.getSettlement() != null) {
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
      // G9: an amount typed in CAD is converted to USD at the cached rate; the wallet stays USD
      BigDecimal fx = request.enteredInCad() ? market.tradeUsdToCad() : null;
      BigDecimal amount = fx == null ? request.amount() : Fx.toUsd(request.amount(), fx);
      if (banks.balanceOf(bank).compareTo(amount) < 0) {
        throw ApiException.invalidField("amount", "That is more than your bank balance.");
      }
      Deposit entered = new Deposit(userId, bank.getId(), amount, idempotencyKey, hash);
      entered.enteredInCad(fx);
      deposit = deposits.save(entered);
    }

    // Step 1: Unit. A failure here leaves no money moved, so a new deposit is not kept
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

    // Step 2: credit the ledger. The money is spendable from here on
    ledger.creditDeposit(deposit);
    deposit.credited(ledger.cash(userId));
    deposit = deposits.save(deposit);
    audit.record(
        AuditEvent.DEPOSIT_COMPLETED,
        userId,
        Map.of("depositId", deposit.getId(), "amount", deposit.getAmount().toPlainString()),
        clientIp);

    // Step 3: start the Alpaca transfer now if we can; the settler finishes it either way
    try {
      deposit = settleAtAlpaca(deposit, broker);
    } catch (ApiException e) {
      log.warn("Alpaca transfer for deposit {} not sent yet: {}", deposit.getId(), e.getCode());
    }
    return new DepositResult(view(deposit), existing == null);
  }

  /**
   * Moves credited deposits along at Alpaca: sends the ACH transfer once the ACH link is approved
   * (about 2 minutes after linking in the sandbox), then follows it until it settles. Runs in the
   * background ({@link BankingSettler}); the user's cash never waits on it.
   */
  public void settlePending() {
    for (Deposit pending : deposits.findBySettlementIn(UNSETTLED)) {
      try {
        locks.withLock(
            pending.getUserId(),
            () -> {
              Deposit current = deposits.findById(pending.getId()).orElse(null);
              if (current == null || !UNSETTLED.contains(current.getSettlement())) {
                return null;
              }
              banks
                  .readyForAch(current.getUserId())
                  .ifPresent(broker -> settleAtAlpaca(current, broker));
              return null;
            });
      } catch (ApiException e) {
        log.warn("Could not settle deposit {}: {}", pending.getId(), e.getCode());
      }
    }
  }

  /** Sends (or re-checks) the Alpaca ACH transfer for a credited deposit. */
  private Deposit settleAtAlpaca(Deposit current, BrokerageAccount broker) {
    if (!broker.achApproved()) {
      return current;
    }
    Optional<Transfer> transfer =
        current.getAlpacaTransferId() == null
            ? Optional.of(
                brokerage.deposit(broker, current.getAmount(), current.getIdempotencyKey()))
            : brokerage.refreshTransfer(broker, current.getAlpacaTransferId());
    if (transfer.isEmpty()) {
      return current;
    }
    current.sent(transfer.get().id());
    if (transfer.get().complete()) {
      current.settled();
    } else if (transfer.get().failed()) {
      ledger.reverseDeposit(current);
      current.rejected(ErrorCode.BROKER_ERROR.name());
      audit.record(
          AuditEvent.DEPOSIT_FAILED,
          current.getUserId(),
          Map.of("depositId", current.getId(), "code", ErrorCode.BROKER_ERROR.name()),
          null);
    }
    return deposits.save(current);
  }

  /** Cash is the ledger balance just after this deposit was credited, or now if it never was. */
  private DepositResponse view(Deposit d) {
    BigDecimal cash =
        d.getCashBalanceAfter() != null ? d.getCashBalanceAfter() : ledger.cash(d.getUserId());
    return new DepositResponse(
        d.getId(),
        d.getBankAccountId(),
        WalletResponse.money(d.getAmount()),
        d.getStatus().name(),
        WalletResponse.money(cash),
        d.getCreatedAt(),
        Fx.rate(d.getFxRate()));
  }

  /** Same account and same amount (500 and 500.00 are the same) → same hash. */
  static String requestHash(DepositRequest request) {
    String canonical =
        request.linkedAccountId()
            + "|"
            + request.amount().stripTrailingZeros().toPlainString()
            + (request.enteredInCad() ? "|CAD" : "");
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
