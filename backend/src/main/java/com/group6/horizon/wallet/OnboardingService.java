package com.group6.horizon.wallet;

import com.group6.horizon.auth.dto.OnboardingStatus;
import com.group6.horizon.bank.BankAccount;
import com.group6.horizon.bank.BankAccountRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Where the user is in onboarding, for {@code /auth/me} (FR-02, FR-03). Read from Horizon's own
 * tables, never from the providers, so it is fast and works when a sandbox is down.
 */
@Service
public class OnboardingService {

  private final BankAccountRepository banks;
  private final DepositRepository deposits;

  public OnboardingService(BankAccountRepository banks, DepositRepository deposits) {
    this.banks = banks;
    this.deposits = deposits;
  }

  /**
   * Funded means at least one deposit has been credited to the ledger. Credits happen as soon as
   * the bank debit succeeds, so a new user is never held on onboarding by Alpaca's ACH clearing. A
   * deposit Alpaca later rejects is reversed and stops counting.
   */
  public OnboardingStatus status(UUID userId) {
    boolean bankLinked = banks.existsByUserIdAndStatus(userId, BankAccount.Status.ACTIVE);
    boolean walletFunded =
        bankLinked && deposits.existsByUserIdAndStatus(userId, Deposit.Status.COMPLETED);
    return new OnboardingStatus(bankLinked, walletFunded, bankLinked && walletFunded);
  }
}
