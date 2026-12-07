package com.group6.horizon.wallet;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Horizon's practice-cash ledger (FR-03). The wallet's cash is Horizon's own record, so a deposit
 * is spendable the moment the bank debit succeeds, while Alpaca settles the ACH transfer in the
 * background. Callers hold the user's lock ({@link com.group6.horizon.bank.UserLocks}); the unique
 * (deposit_id, kind) constraint is the backstop against a double credit.
 */
@Service
public class Ledger {

  private final LedgerRepository entries;

  public Ledger(LedgerRepository entries) {
    this.entries = entries;
  }

  public BigDecimal cash(UUID userId) {
    return entries.cashOf(userId);
  }

  /**
   * Moves a trade's cash: {@code total} out for a buy, in for a sell. Only the trade engine calls
   * this, inside its transaction and while it holds the user's row lock; the unique trade_id
   * constraint stops a trade moving cash twice.
   */
  public void recordTrade(UUID userId, UUID tradeId, boolean buy, BigDecimal total) {
    entries.save(
        LedgerEntry.forTrade(
            userId,
            buy ? LedgerEntry.Kind.TRADE_BUY : LedgerEntry.Kind.TRADE_SELL,
            buy ? total.negate() : total,
            tradeId));
  }

  /** Credits a deposit once; repeating it changes nothing. */
  void creditDeposit(Deposit deposit) {
    if (!entries.existsByDepositIdAndKind(deposit.getId(), LedgerEntry.Kind.DEPOSIT)) {
      entries.save(
          new LedgerEntry(
              deposit.getUserId(), LedgerEntry.Kind.DEPOSIT, deposit.getAmount(), deposit.getId()));
    }
  }

  /** Takes a deposit's credit back once, after Alpaca refused the transfer. */
  void reverseDeposit(Deposit deposit) {
    if (entries.existsByDepositIdAndKind(deposit.getId(), LedgerEntry.Kind.DEPOSIT)
        && !entries.existsByDepositIdAndKind(deposit.getId(), LedgerEntry.Kind.DEPOSIT_REVERSAL)) {
      entries.save(
          new LedgerEntry(
              deposit.getUserId(),
              LedgerEntry.Kind.DEPOSIT_REVERSAL,
              deposit.getAmount().negate(),
              deposit.getId()));
    }
  }
}
