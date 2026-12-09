package com.group6.horizon.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.TestAuthKey;
import com.group6.horizon.TestcontainersConfiguration;
import com.group6.horizon.Together;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.auth.CookieService;
import com.group6.horizon.bank.AlpacaClient.AlpacaException;
import com.group6.horizon.bank.UnitClient.UnitException;
import com.group6.horizon.mail.RecordingEmailSender;
import com.group6.horizon.market.MarketService;
import com.group6.horizon.wallet.DepositService;
import jakarta.servlet.http.Cookie;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Bank link and wallet funding end to end against Postgres, with Unit and Alpaca replaced by mocks
 * (FR-02, FR-03, NFR-04; TC007 to TC009, TC031). The wire formats are covered by {@link
 * UnitClientTest} and {@link AlpacaClientTest}; the real sandboxes are smoke-tested by hand.
 */
@SpringBootTest(
    properties = {
      "app.alpaca.poll-attempts=2",
      "app.alpaca.poll-interval=0s",
      // The tests run the settler by hand
      "app.banking.settle-enabled=false"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class BankingIntegrationTest {

  private static final String FULL_ACCOUNT_NUMBER = "1000006789";
  private static final String ALPACA_ID = "b9b19618-22dd-4e80-8432-fc9e1ba0b27d";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private ObjectMapper json;
  @Autowired private DepositService depositService;
  @Autowired private BankLinkService bankLinkService;

  @MockitoBean private UnitClient unit;
  @MockitoBean private AlpacaClient alpaca;
  @MockitoSpyBean private MarketService market;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() {
    jdbc.execute(
        "TRUNCATE ledger_entries, deposits, bank_accounts, brokerage_accounts, audit_log, refresh_sessions, users"
            + " RESTART IDENTITY CASCADE");
    happyProviders();
  }

  /** Both sandboxes approve everything at once, as they usually do. */
  private void happyProviders() {
    when(unit.createApplication(any()))
        .thenReturn(new UnitClient.Application("53", "Approved", "8"));
    when(unit.createCheckingAccount(eq("8"), any())).thenReturn(unitAccount("0.00"));
    when(unit.getAccount("10002")).thenReturn(unitAccount("10000.00"));
    when(unit.sendAch(anyString(), any(), any(), any()))
        .thenReturn(new UnitClient.Payment("77", "Pending"));

    AlpacaClient.Account active =
        new AlpacaClient.Account(ALPACA_ID, "930123456", "ACTIVE", "ACTIVE");
    when(alpaca.createAccount(any())).thenReturn(active);
    when(alpaca.getAccount(ALPACA_ID)).thenReturn(active);
    when(alpaca.listAchRelationships(ALPACA_ID)).thenReturn(List.of());
    when(alpaca.createAchRelationship(eq(ALPACA_ID), anyString(), anyString(), anyString()))
        .thenReturn(new AlpacaClient.AchRelationship("rel-1", "APPROVED"));
    when(alpaca.createAchDeposit(eq(ALPACA_ID), eq("rel-1"), any(), any()))
        .thenReturn(transfer("QUEUED"));
  }

  private static UnitClient.DepositAccount unitAccount(String available) {
    return new UnitClient.DepositAccount(
        "10002", "812345678", FULL_ACCOUNT_NUMBER, new BigDecimal(available), "Open");
  }

  // ---------------------------------------------------------------- linking

  @Test
  void linkOpensBothAccountsAndNeverShowsTheFullNumber() throws Exception {
    // TC007
    Cookie user = signUp("ada@example.com");

    MvcResult linked =
        mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("ACTIVE"))
            .andExpect(jsonPath("$.institutionName").value("Unit Sandbox Bank"))
            .andExpect(jsonPath("$.mask").value("6789"))
            .andExpect(jsonPath("$.bankBalance").value("10000.00"))
            .andReturn();
    assertThat(linked.getResponse().getContentAsString()).doesNotContain(FULL_ACCOUNT_NUMBER);

    // The ACH link was made with Unit's real numbers, server side only
    verify(alpaca)
        .createAchRelationship(ALPACA_ID, "Horizon Practice", FULL_ACCOUNT_NUMBER, "812345678");
    verify(unit).payInSandbox("10002", new BigDecimal("10000.00"));
    assertThat(jdbc.queryForObject("SELECT account_mask FROM bank_accounts", String.class))
        .isEqualTo("6789");
    assertThat(auditLog.findAll()).anyMatch(e -> e.getEventType() == AuditEvent.BANK_LINKED);

    mvc.perform(get("/api/v1/bank/accounts").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].mask").value("6789"))
        .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.bankLinked").value(true))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(false));
  }

  @Test
  void linkingTwiceOpensNothingNew() throws Exception {
    Cookie user = signUp("ada@example.com");
    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated());

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    verify(unit, times(1)).createApplication(any());
    verify(unit, times(1)).createCheckingAccount(any(), any());
    verify(unit, times(1)).payInSandbox(any(), any());
    verify(alpaca, times(1)).createAccount(any());
  }

  @Test
  void anAlpacaFailureReturns502AndARetryResumesWithoutReopeningUnit() throws Exception {
    // TC031
    Cookie user = signUp("ada@example.com");
    when(alpaca.createAccount(any()))
        .thenThrow(new AlpacaException(500, "sandbox down", null))
        .thenReturn(new AlpacaClient.Account(ALPACA_ID, "930123456", "ACTIVE", "ACTIVE"));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("BROKER_ERROR"))
        .andExpect(
            jsonPath("$.detail")
                .value(
                    org.hamcrest.Matchers.not(
                        org.hamcrest.Matchers.containsString("sandbox down"))));
    // Recorded as FAILED so the user can retry instead of waiting on a link nothing finishes
    assertThat(jdbc.queryForObject("SELECT status FROM bank_accounts", String.class))
        .isEqualTo("FAILED");

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    verify(unit, times(1)).createApplication(any());
    verify(unit, times(1)).createCheckingAccount(any(), any());
    verify(unit, times(1)).payInSandbox(any(), any());
  }

  @Test
  void aUnitFailureReturns502BankProviderError() throws Exception {
    // TC031
    Cookie user = signUp("ada@example.com");
    when(unit.createApplication(any())).thenThrow(new UnitException(503, "down", null));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("BANK_PROVIDER_ERROR"));
    verify(alpaca, never()).createAccount(any());
  }

  @Test
  void aLinkLeftPendingByAFailedAttemptShowsFailedAndARetryFinishesIt() throws Exception {
    // Seen live on Dec 7: a failed first attempt left the link PENDING and the page waited forever
    Cookie user = signUp("ada@example.com");
    when(unit.createApplication(any()))
        .thenThrow(new UnitException(401, "bad token", null))
        .thenReturn(new UnitClient.Application("53", "Approved", "8"));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isBadGateway());
    // A row from before failures were recorded: PENDING, with no Alpaca account to settle
    jdbc.update("UPDATE bank_accounts SET status = 'PENDING'");
    mvc.perform(get("/api/v1/bank/accounts").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$[0].status").value("FAILED"));
    bankLinkService.settlePending(); // the settler cannot finish it
    assertThat(jdbc.queryForObject("SELECT status FROM bank_accounts", String.class))
        .isEqualTo("PENDING");

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
    mvc.perform(get("/api/v1/bank/accounts").cookie(user))
        .andExpect(jsonPath("$[0].status").value("ACTIVE"));
  }

  @Test
  void anAccountStillSettlingIsReportedPending() throws Exception {
    Cookie user = signUp("ada@example.com");
    AlpacaClient.Account submitted =
        new AlpacaClient.Account(ALPACA_ID, "930123456", "SUBMITTED", "INACTIVE");
    when(alpaca.createAccount(any())).thenReturn(submitted);
    when(alpaca.getAccount(ALPACA_ID)).thenReturn(submitted);

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING"));
    verify(alpaca, never()).createAchRelationship(any(), any(), any(), any());
  }

  @Test
  void anActiveAccountWithCryptoOnlyApprovedStillLinks() throws Exception {
    // Seen in the real sandbox on Dec 6: status ACTIVE, crypto_status APPROVED
    Cookie user = signUp("ada@example.com");
    AlpacaClient.Account active =
        new AlpacaClient.Account(ALPACA_ID, "930123456", "ACTIVE", "APPROVED");
    when(alpaca.createAccount(any())).thenReturn(active);
    when(alpaca.getAccount(ALPACA_ID)).thenReturn(active);

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
    assertThat(jdbc.queryForObject("SELECT crypto_status FROM brokerage_accounts", String.class))
        .isEqualTo("APPROVED");
  }

  @Test
  void bankEndpointsNeedASession() throws Exception {
    mvc.perform(get("/api/v1/bank/accounts")).andExpect(status().isUnauthorized());
    mvc.perform(get("/api/v1/wallet")).andExpect(status().isUnauthorized());
  }

  @Test
  void linkingAndFundingNeedTheCsrfToken() throws Exception {
    // NFR-02: a signed-in POST without X-XSRF-TOKEN is refused, and nothing is opened
    Cookie user = signUp("ada@example.com");
    mvc.perform(post("/api/v1/bank/accounts").cookie(user))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    mvc.perform(
            post("/api/v1/wallet/deposits")
                .cookie(user)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"linkedAccountId\":\"" + UUID.randomUUID() + "\",\"amount\":\"5.00\"}"))
        .andExpect(status().isForbidden())
        .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    verify(unit, never()).createApplication(any());
    verify(unit, never()).sendAch(any(), any(), any(), any());
  }

  // ---------------------------------------------------------------- funding

  @Test
  void fundingMovesMoneyOnceAndAReplayReturnsTheSameDeposit() throws Exception {
    // TC008
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();

    MvcResult first =
        fund(user, key, accountId, "500.00")
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.status").value("COMPLETED"))
            .andExpect(jsonPath("$.amount").value("500.00"))
            .andExpect(jsonPath("$.cashBalance").value("500.00"))
            .andReturn();

    fund(user, key, accountId, "500")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.id").value(id(first)));

    verify(unit, times(1)).sendAch(eq("10002"), any(), any(), eq(key));
    // The ACH transfer carries the same key, so Alpaca never receives it twice
    verify(alpaca, times(1)).createAchDeposit(ALPACA_ID, "rel-1", new BigDecimal("500.00"), key);
    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("SENT");
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(true))
        .andExpect(jsonPath("$.onboarding.complete").value(true));
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cashBalance").value("500.00"))
        .andExpect(jsonPath("$.buyingPower").value("500.00"));
  }

  @Test
  void anAmountInCadIsDepositedInUsd() throws Exception {
    // G9: CA$690.00 at 1.38 is $500.00; the wallet and both providers only see USD
    doReturn(new BigDecimal("1.380000")).when(market).tradeUsdToCad();
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();

    mvc.perform(
            post("/api/v1/wallet/deposits")
                .with(csrf())
                .cookie(user)
                .header("Idempotency-Key", key.toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    """
                    {"linkedAccountId": "%s", "amount": "690.00", "currency": "CAD"}
                    """
                        .formatted(accountId)))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.amount").value("500.00"))
        .andExpect(jsonPath("$.cashBalance").value("500.00"))
        .andExpect(jsonPath("$.fxRate").value("1.380000"));

    verify(alpaca, times(1)).createAchDeposit(ALPACA_ID, "rel-1", new BigDecimal("500.00"), key);
    assertThat(jdbc.queryForObject("SELECT fx_rate FROM deposits", BigDecimal.class))
        .isEqualByComparingTo("1.38");
    // The same number in USD is a different deposit
    fund(user, key, accountId, "690.00")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
  }

  @Test
  void theSameDepositKeySentTwiceAtOnceMovesMoneyOnce() throws Exception {
    // T20: a double-clicked "Add funds" from two tabs. The per-user lock and the unique key
    // let one deposit through; the others replay it
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();
    List<Object> statuses =
        Together.times(
            5, () -> fund(user, key, accountId, "500.00").andReturn().getResponse().getStatus());

    assertThat(statuses).containsOnly(201, 200);
    assertThat(statuses).filteredOn(s -> s.equals(201)).hasSize(1);
    verify(unit, times(1)).sendAch(any(), any(), any(), eq(key));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM deposits", Integer.class)).isEqualTo(1);
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(jsonPath("$.cashBalance").value("500.00"));
  }

  @Test
  void aReusedKeyWithAnotherAmountIsRefused() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();
    fund(user, key, accountId, "500.00").andExpect(status().isCreated());

    fund(user, key, accountId, "600.00")
        .andExpect(status().isConflict())
        .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    verify(unit, times(1)).sendAch(any(), any(), any(), any());
  }

  @ParameterizedTest
  @ValueSource(strings = {"0", "0.00", "-5.00", "1000000.01", "12.345"})
  void aBadAmountIsRefused(String amount) throws Exception {
    // TC009
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);

    fund(user, UUID.randomUUID(), accountId, amount)
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
        .andExpect(jsonPath("$.fieldErrors.amount").exists());
    verify(unit, never()).sendAch(any(), any(), any(), any());
  }

  @Test
  void moreThanTheBankBalanceIsRefused() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);

    fund(user, UUID.randomUUID(), accountId, "10000.01")
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.fieldErrors.amount").value("That is more than your bank balance."));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM deposits", Integer.class)).isZero();
  }

  @Test
  void aMissingIdempotencyKeyIsRefused() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    mvc.perform(
            post("/api/v1/wallet/deposits")
                .with(csrf())
                .cookie(user)
                .contentType(MediaType.APPLICATION_JSON)
                .content(depositJson(accountId, "5.00")))
        .andExpect(status().isBadRequest());
  }

  @Test
  void cashIsTheSumOfCreditedDeposits() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    fund(user, UUID.randomUUID(), accountId, "500.00").andExpect(status().isCreated());

    fund(user, UUID.randomUUID(), accountId, "250.00")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.cashBalance").value("750.00"));
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(jsonPath("$.cashBalance").value("750.00"))
        .andExpect(jsonPath("$.buyingPower").value("750.00"));
  }

  @Test
  void anAlpacaOutageDoesNotHoldUpTheMoney() throws Exception {
    // The ledger credits the deposit at once; the settler sends the transfer when Alpaca is back
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    when(alpaca.createAchDeposit(any(), any(), any(), any()))
        .thenThrow(new AlpacaException(500, "down", null))
        .thenReturn(transfer("QUEUED"));

    fund(user, UUID.randomUUID(), accountId, "500.00")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("COMPLETED"))
        .andExpect(jsonPath("$.cashBalance").value("500.00"));
    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("WAITING");
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(true));

    depositService.settlePending();

    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("SENT");
    verify(alpaca, times(2)).createAchDeposit(any(), any(), any(), any());
    verify(unit, times(1)).sendAch(any(), any(), any(), any());
  }

  @Test
  void aUnitFailureKeepsNoDeposit() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    when(unit.sendAch(any(), any(), any(), any())).thenThrow(new UnitException(500, "down", null));

    fund(user, UUID.randomUUID(), accountId, "500.00")
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("BANK_PROVIDER_ERROR"));
    assertThat(jdbc.queryForObject("SELECT count(*) FROM deposits", Integer.class)).isZero();
    verify(alpaca, never()).createAchDeposit(any(), any(), any(), any());
  }

  @Test
  void anotherUsersAccountIsNotFound() throws Exception {
    Cookie ada = signUp("ada@example.com");
    String adasAccount = link(ada);
    Cookie bob = signUp("bob@example.com");

    fund(bob, UUID.randomUUID(), adasAccount, "5.00")
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    mvc.perform(get("/api/v1/wallet").cookie(bob))
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    mvc.perform(get("/api/v1/bank/accounts").cookie(bob))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(0));
    verify(unit, never()).sendAch(any(), any(), any(), any());
  }

  // ---------------------------------------------------------------- settling in the background

  @Test
  void theAchTransferSettlesInTheBackground() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    fund(user, UUID.randomUUID(), accountId, "500.00").andExpect(status().isCreated());

    when(alpaca.findTransfer(ALPACA_ID, "tr-1")).thenReturn(Optional.of(transfer("QUEUED")));
    depositService.settlePending(); // still clearing: nothing changes
    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("SENT");

    when(alpaca.findTransfer(ALPACA_ID, "tr-1")).thenReturn(Optional.of(transfer("COMPLETE")));
    depositService.settlePending();

    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("SETTLED");
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(jsonPath("$.cashBalance").value("500.00"));
  }

  @Test
  void aRejectedTransferReversesTheCreditOnce() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();
    fund(user, key, accountId, "500.00").andExpect(status().isCreated());

    when(alpaca.findTransfer(ALPACA_ID, "tr-1")).thenReturn(Optional.of(transfer("REJECTED")));
    depositService.settlePending();
    depositService.settlePending();

    assertThat(jdbc.queryForObject("SELECT status FROM deposits", String.class))
        .isEqualTo("FAILED");
    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("REJECTED");
    assertThat(jdbc.queryForObject("SELECT count(*) FROM ledger_entries", Integer.class))
        .isEqualTo(2);
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(jsonPath("$.cashBalance").value("0.00"));
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(false));
    assertThat(auditLog.findAll()).anyMatch(e -> e.getEventType() == AuditEvent.DEPOSIT_FAILED);
    // Final: replaying the key returns the reversed deposit and moves no money
    fund(user, key, accountId, "500.00")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("FAILED"));
    verify(unit, times(1)).sendAch(any(), any(), any(), any());
  }

  @Test
  void aDepositWaitsForAchApprovalThenSendsTheTransfer() throws Exception {
    Cookie user = signUp("ada@example.com");
    AlpacaClient.AchRelationship queued = new AlpacaClient.AchRelationship("rel-1", "QUEUED");
    when(alpaca.createAchRelationship(eq(ALPACA_ID), anyString(), anyString(), anyString()))
        .thenReturn(queued);
    when(alpaca.listAchRelationships(ALPACA_ID))
        .thenReturn(List.of()) // before creating it
        .thenReturn(List.of(queued));
    String accountId = link(user);

    fund(user, UUID.randomUUID(), accountId, "500.00")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.cashBalance").value("500.00"));
    verify(alpaca, never()).createAchDeposit(any(), any(), any(), any());

    when(alpaca.listAchRelationships(ALPACA_ID))
        .thenReturn(List.of(new AlpacaClient.AchRelationship("rel-1", "APPROVED")));
    depositService.settlePending();

    verify(alpaca, times(1)).createAchDeposit(eq(ALPACA_ID), eq("rel-1"), any(), any());
    assertThat(jdbc.queryForObject("SELECT settlement FROM deposits", String.class))
        .isEqualTo("SENT");
  }

  @Test
  void aLinkDoesNotWaitForAchApproval() throws Exception {
    // Deposits are credited by Horizon's ledger, so the ~2 minute ACH approval does not hold up
    // onboarding
    Cookie user = signUp("ada@example.com");
    AlpacaClient.AchRelationship queued = new AlpacaClient.AchRelationship("rel-1", "QUEUED");
    when(alpaca.createAchRelationship(eq(ALPACA_ID), anyString(), anyString(), anyString()))
        .thenReturn(queued);
    when(alpaca.listAchRelationships(ALPACA_ID))
        .thenReturn(List.of()) // before creating it
        .thenReturn(List.of(queued));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.bankLinked").value(true));
    verify(alpaca, times(1)).createAchRelationship(any(), any(), any(), any());
  }

  @Test
  void anAchRelationshipFailureDoesNotBlockTheLink() throws Exception {
    Cookie user = signUp("ada@example.com");
    when(alpaca.createAchRelationship(any(), any(), any(), any()))
        .thenThrow(new AlpacaException(500, "down", null));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
    String accountId =
        json.readTree(
                mvc.perform(get("/api/v1/bank/accounts").cookie(user))
                    .andReturn()
                    .getResponse()
                    .getContentAsString())
            .get(0)
            .get("id")
            .asText();
    fund(user, UUID.randomUUID(), accountId, "500.00").andExpect(status().isCreated());
  }

  @Test
  void anAlpacaAccountOpenedByACrashedAttemptIsFoundAgain() throws Exception {
    // Alpaca opened the account but Horizon never saved its id: the retry gets 409 for the email
    Cookie user = signUp("ada@example.com");
    when(alpaca.createAccount(any()))
        .thenThrow(
            new AlpacaException(409, "an account with the requested email already exists", null));
    when(alpaca.findAccountByEmail(anyString()))
        .thenReturn(
            Optional.of(new AlpacaClient.Account(ALPACA_ID, "930123456", "ACTIVE", "ACTIVE")));

    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("ACTIVE"));
    assertThat(
            jdbc.queryForObject("SELECT alpaca_account_id FROM brokerage_accounts", String.class))
        .isEqualTo(ALPACA_ID);
  }

  @Test
  void theSettlerNeverOpensAnAlpacaAccountItself() throws Exception {
    // Opening one needs the user's request; a link that failed before Alpaca waits for a retry
    Cookie user = signUp("ada@example.com");
    when(alpaca.createAccount(any())).thenThrow(new AlpacaException(500, "down", null));
    mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
        .andExpect(status().isBadGateway());

    bankLinkService.settlePending();

    verify(alpaca, times(1)).createAccount(any());
  }

  // ---------------------------------------------------------------- helpers

  private static AlpacaClient.Transfer transfer(String status) {
    return new AlpacaClient.Transfer("tr-1", status, new BigDecimal("500"));
  }

  private Cookie signUp(String email) throws Exception {
    MvcResult result =
        mvc.perform(
                post("/api/v1/auth/register")
                    .with(csrf())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email": "%s", "password": "correct-horse-battery", "displayName": "Ada"}
                        """
                            .formatted(email)))
            .andExpect(status().isCreated())
            .andReturn();
    return result.getResponse().getCookie(CookieService.ACCESS_COOKIE);
  }

  private String link(Cookie user) throws Exception {
    return id(
        mvc.perform(post("/api/v1/bank/accounts").with(csrf()).cookie(user))
            .andExpect(status().isCreated())
            .andReturn());
  }

  private org.springframework.test.web.servlet.ResultActions fund(
      Cookie user, UUID key, String accountId, String amount) throws Exception {
    return mvc.perform(
        post("/api/v1/wallet/deposits")
            .with(csrf())
            .cookie(user)
            .header("Idempotency-Key", key.toString())
            .contentType(MediaType.APPLICATION_JSON)
            .content(depositJson(accountId, amount)));
  }

  private static String depositJson(String accountId, String amount) {
    return """
        {"linkedAccountId": "%s", "amount": "%s"}
        """
        .formatted(accountId, amount);
  }

  private String id(MvcResult result) throws Exception {
    JsonNode node = json.readTree(result.getResponse().getContentAsString());
    return Optional.ofNullable(node.get("id")).map(JsonNode::asText).orElseThrow();
  }
}
