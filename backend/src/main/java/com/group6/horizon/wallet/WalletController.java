package com.group6.horizon.wallet;

import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.wallet.DepositService.DepositResult;
import com.group6.horizon.wallet.dto.DepositRequest;
import com.group6.horizon.wallet.dto.DepositResponse;
import com.group6.horizon.wallet.dto.WalletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Wallet endpoints from docs/openapi.yaml (FR-03). The user always comes from the session. */
@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {

  private final WalletService wallet;
  private final DepositService deposits;

  public WalletController(WalletService wallet, DepositService deposits) {
    this.wallet = wallet;
    this.deposits = deposits;
  }

  @GetMapping
  public WalletResponse get(@AuthenticationPrincipal Jwt jwt) {
    return wallet.wallet(UUID.fromString(jwt.getSubject()));
  }

  /** 201 for a new deposit, 200 when the same Idempotency-Key is replayed (TC008). */
  @PostMapping("/deposits")
  public ResponseEntity<DepositResponse> deposit(
      @AuthenticationPrincipal Jwt jwt,
      @RequestHeader("Idempotency-Key") UUID idempotencyKey,
      @Valid @RequestBody DepositRequest body,
      HttpServletRequest request) {
    DepositResult result =
        deposits.fund(
            UUID.fromString(jwt.getSubject()), idempotencyKey, body, ClientInfo.from(request).ip());
    return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(result.deposit());
  }
}
