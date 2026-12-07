package com.group6.horizon.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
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
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogRepository;
import com.group6.horizon.auth.CookieService;
import com.group6.horizon.bank.AlpacaClient.AlpacaException;
import com.group6.horizon.bank.UnitClient.UnitException;
import com.group6.horizon.mail.RecordingEmailSender;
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
      "app.alpaca.firm-account-id=" + BankingIntegrationTest.FIRM_ID,
      // The tests run the settler by hand
      "app.banking.settle-enabled=false"
    })
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, RecordingEmailSender.Config.class})
class BankingIntegrationTest {

  private static final String FULL_ACCOUNT_NUMBER = "1000006789";
  private static final String ALPACA_ID = "b9b19618-22dd-4e80-8432-fc9e1ba0b27d";
  static final String FIRM_ID = "8f8d7c2e-1b0a-4c3d-9e8f-7a6b5c4d3e2f";

  @Autowired private MockMvc mvc;
  @Autowired private JdbcTemplate jdbc;
  @Autowired private AuditLogRepository auditLog;
  @Autowired private ObjectMapper json;
  @Autowired private DepositService depositService;
  @Autowired private BankLinkService bankLinkService;

  @MockitoBean private UnitClient unit;
  @MockitoBean private AlpacaClient alpaca;

  @DynamicPropertySource
  static void authKey(DynamicPropertyRegistry registry) {
    TestAuthKey.register(registry);
  }

  @BeforeEach
  void setUp() {
    jdbc.execute(
        "TRUNCATE deposits, bank_accounts, brokerage_accounts, audit_log, refresh_sessions, users"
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
    when(alpaca.createCashJournal(eq(FIRM_ID), eq(ALPACA_ID), any(), any()))
        .thenReturn(executed("jnl-1"));
    when(alpaca.getTradingAccount(ALPACA_ID))
        .thenReturn(
            new AlpacaClient.TradingAccount(new BigDecimal("500.00"), new BigDecimal("500.00")));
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
    // Journaled from the firm account with the same key, so Alpaca never credits it twice
    verify(alpaca, times(1)).createCashJournal(FIRM_ID, ALPACA_ID, new BigDecimal("500.00"), key);
    verify(alpaca, never()).createAchDeposit(any(), any(), any(), any());
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(true))
        .andExpect(jsonPath("$.onboarding.complete").value(true));
    mvc.perform(get("/api/v1/wallet").cookie(user))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cashBalance").value("500.00"))
        .andExpect(jsonPath("$.buyingPower").value("500.00"));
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
  void anAlpacaFailureMarksTheDepositFailedAndTheSameKeyRetriesOnlyAlpaca() throws Exception {
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    UUID key = UUID.randomUUID();
    when(alpaca.createCashJournal(any(), any(), any(), any()))
        .thenThrow(new AlpacaException(500, "down", null))
        .thenReturn(executed("jnl-1"));

    fund(user, key, accountId, "500.00")
        .andExpect(status().isBadGateway())
        .andExpect(jsonPath("$.code").value("BROKER_ERROR"));
    assertThat(jdbc.queryForObject("SELECT status FROM deposits", String.class))
        .isEqualTo("FAILED");
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(false));
    assertThat(jdbc.queryForObject("SELECT unit_payment_id FROM deposits", String.class))
        .isEqualTo("77");

    fund(user, key, accountId, "500.00")
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("COMPLETED"));
    // Unit paid out exactly once across both attempts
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
    verify(alpaca, never()).createCashJournal(any(), any(), any(), any());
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
  void aJournalOverTheLimitCompletesInTheBackground() throws Exception {
    // In the sandbox, journals over the firm's limit stay pending until end of day
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    when(alpaca.createCashJournal(any(), any(), any(), any())).thenReturn(journal("pending"));
    when(alpaca.getJournal("jnl-1")).thenReturn(journal("pending"));
    when(alpaca.getTradingAccount(ALPACA_ID))
        .thenReturn(new AlpacaClient.TradingAccount(BigDecimal.ZERO, BigDecimal.ZERO));

    fund(user, UUID.randomUUID(), accountId, "500.00")
        .andExpect(status().isCreated())
        .andExpect(jsonPath("$.status").value("PENDING"))
        .andExpect(jsonPath("$.cashBalance").value("0.00"));

    depositService.settlePending(); // still pending: nothing changes
    assertThat(jdbc.queryForObject("SELECT status FROM deposits", String.class))
        .isEqualTo("PENDING");
    // Onboarding is done while the money waits, so a new user is not stuck (T12)
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(true))
        .andExpect(jsonPath("$.onboarding.depositPending").value(true))
        .andExpect(jsonPath("$.onboarding.complete").value(true));

    when(alpaca.getJournal("jnl-1")).thenReturn(executed("jnl-1"));
    when(alpaca.getTradingAccount(ALPACA_ID))
        .thenReturn(
            new AlpacaClient.TradingAccount(new BigDecimal("500.00"), new BigDecimal("500.00")));
    depositService.settlePending();

    assertThat(jdbc.queryForObject("SELECT status FROM deposits", String.class))
        .isEqualTo("COMPLETED");
    assertThat(jdbc.queryForObject("SELECT cash_balance_after FROM deposits", BigDecimal.class))
        .isEqualByComparingTo("500.00");
    mvc.perform(get("/api/v1/auth/me").cookie(user))
        .andExpect(jsonPath("$.onboarding.walletFunded").value(true))
        .andExpect(jsonPath("$.onboarding.depositPending").value(false));
    verify(unit, times(1)).sendAch(any(), any(), any(), any());
    verify(alpaca, times(1)).createCashJournal(any(), any(), any(), any());
  }

  @Test
  void anAchDepositFromBeforeJournalsStillSettles() throws Exception {
    // Deposits made before the switch hold an ACH transfer id, which the journal lookup 404s on
    Cookie user = signUp("ada@example.com");
    String accountId = link(user);
    when(alpaca.createCashJournal(any(), any(), any(), any())).thenReturn(journal("pending"));
    when(alpaca.getJournal("jnl-1")).thenReturn(journal("pending"));
    fund(user, UUID.randomUUID(), accountId, "500.00")
        .andExpect(jsonPath("$.status").value("PENDING"));
    jdbc.update("UPDATE deposits SET alpaca_transfer_id = 'tr-legacy'");

    when(alpaca.getJournal("tr-legacy")).thenThrow(new AlpacaException(404, "not found", null));
    when(alpaca.findTransfer(ALPACA_ID, "tr-legacy"))
        .thenReturn(
            Optional.of(new AlpacaClient.Transfer("tr-legacy", "COMPLETE", new BigDecimal("500"))));
    depositService.settlePending();

    assertThat(jdbc.queryForObject("SELECT status FROM deposits", String.class))
        .isEqualTo("COMPLETED");
  }

  @Test
  void aLinkDoesNotWaitForAchApproval() throws Exception {
    // Deposits are journaled, so the ~2 minute ACH approval no longer holds up onboarding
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

  private static AlpacaClient.Journal executed(String id) {
    return new AlpacaClient.Journal(id, "executed", new BigDecimal("500"));
  }

  private static AlpacaClient.Journal journal(String status) {
    return new AlpacaClient.Journal("jnl-1", status, new BigDecimal("500"));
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
