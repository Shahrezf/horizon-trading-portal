package com.group6.horizon.bank;

import com.group6.horizon.bank.BankLinkService.LinkResult;
import com.group6.horizon.bank.dto.LinkedAccountResponse;
import com.group6.horizon.common.ClientInfo;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Bank endpoints from docs/openapi.yaml (FR-02). The user always comes from the session. */
@RestController
@RequestMapping("/api/v1/bank/accounts")
public class BankController {

  private final BankLinkService banks;

  public BankController(BankLinkService banks) {
    this.banks = banks;
  }

  @GetMapping
  public List<LinkedAccountResponse> list(@AuthenticationPrincipal Jwt jwt) {
    return banks.linkedAccounts(UUID.fromString(jwt.getSubject()));
  }

  /** No body: the sandbox accounts are opened for a made-up identity, never the user's own. */
  @PostMapping
  public ResponseEntity<LinkedAccountResponse> link(
      @AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
    LinkResult result =
        banks.link(UUID.fromString(jwt.getSubject()), ClientInfo.from(request).ip());
    return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
        .body(result.account());
  }
}
