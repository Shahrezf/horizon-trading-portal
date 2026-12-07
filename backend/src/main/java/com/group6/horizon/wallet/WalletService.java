package com.group6.horizon.wallet;

import com.group6.horizon.bank.BankAccount;
import com.group6.horizon.bank.BankAccountRepository;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.wallet.dto.WalletResponse;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * The practice wallet (FR-03): cash from Horizon's own ledger, so it is fast, counts deposits the
 * moment they are credited, and works while a sandbox is down. Buying power equals cash until
 * trading (T13) holds cash for open orders.
 */
@Service
public class WalletService {

  private final BankAccountRepository banks;
  private final Ledger ledger;

  public WalletService(BankAccountRepository banks, Ledger ledger) {
    this.banks = banks;
    this.ledger = ledger;
  }

  public WalletResponse wallet(UUID userId) {
    if (!banks.existsByUserIdAndStatus(userId, BankAccount.Status.ACTIVE)) {
      throw noWallet();
    }
    BigDecimal cash = ledger.cash(userId);
    return WalletResponse.of(cash, cash);
  }

  static ApiException noWallet() {
    return new ApiException(
        HttpStatus.NOT_FOUND,
        ErrorCode.ACCOUNT_NOT_FOUND,
        "Link a bank account to open your wallet.");
  }
}
