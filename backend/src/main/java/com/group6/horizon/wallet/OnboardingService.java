package com.group6.horizon.wallet;

import com.group6.horizon.auth.dto.OnboardingStatus;
import com.group6.horizon.bank.BankAccount;
import com.group6.horizon.bank.BankAccountRepository;
import java.util.EnumSet;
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
   * A deposit that is still clearing counts as funded: the money has left the Unit account and
   * Alpaca can take hours or business days to settle ACH, so waiting for COMPLETED would strand a
   * new user on onboarding. {@code depositPending} lets the dashboard say the money is on its way.
   * A deposit that fails while clearing stops counting, which sends the user back to fund again.
   */
  public OnboardingStatus status(UUID userId) {
    boolean bankLinked = banks.existsByUserIdAndStatus(userId, BankAccount.Status.ACTIVE);
    boolean walletFunded =
        bankLinked
            && deposits.existsByUserIdAndStatusIn(
                userId, EnumSet.of(Deposit.Status.PENDING, Deposit.Status.COMPLETED));
    boolean depositPending =
        walletFunded && deposits.existsByUserIdAndStatus(userId, Deposit.Status.PENDING);
    return new OnboardingStatus(
        bankLinked, walletFunded, depositPending, bankLinked && walletFunded);
  }
}
