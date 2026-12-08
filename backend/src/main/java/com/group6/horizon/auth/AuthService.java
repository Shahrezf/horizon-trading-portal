package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.auth.TokenService.Invalid;
import com.group6.horizon.auth.TokenService.Reused;
import com.group6.horizon.auth.TokenService.Rotated;
import com.group6.horizon.auth.dto.CurrentUserResponse;
import com.group6.horizon.auth.dto.LoginRequest;
import com.group6.horizon.auth.dto.OnboardingStatus;
import com.group6.horizon.auth.dto.RegisterRequest;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ClientInfo;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.wallet.OnboardingService;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Register, login, refresh, logout and the current user (FR-01, NFR-03). */
@Service
public class AuthService {

  /** A signed-in user plus the raw tokens the controller puts in cookies. */
  public record Session(User user, String accessToken, String refreshToken) {}

  private final UserRepository users;
  private final TokenService tokens;
  private final AuditLogService audit;
  private final PasswordEncoder passwordEncoder;
  private final EmailVerificationService verification;
  private final OnboardingService onboarding;
  private final LoginThrottle loginThrottle;

  /** Compared against when the email is unknown, so a miss costs the same BCrypt time as a hit. */
  private final String dummyHash;

  public AuthService(
      UserRepository users,
      TokenService tokens,
      AuditLogService audit,
      PasswordEncoder passwordEncoder,
      EmailVerificationService verification,
      OnboardingService onboarding,
      LoginThrottle loginThrottle) {
    this.users = users;
    this.tokens = tokens;
    this.audit = audit;
    this.passwordEncoder = passwordEncoder;
    this.verification = verification;
    this.onboarding = onboarding;
    this.loginThrottle = loginThrottle;
    this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
  }

  @Transactional
  public Session register(RegisterRequest request, ClientInfo client) {
    String email = normalize(request.email());
    if (users.existsByEmail(email)) {
      throw emailTaken();
    }
    User user =
        new User(email, passwordEncoder.encode(request.password()), request.displayName().trim());
    try {
      users.saveAndFlush(user);
    } catch (DataIntegrityViolationException e) {
      throw emailTaken(); // lost a race with a concurrent registration
    }
    // Signed in straight away but unverified; the email goes out after commit
    verification.sendFirst(user);
    // TODO(shahrez, FR-04): create the empty portfolio once V3 adds portfolios
    return startSession(user, client);
  }

  @Transactional
  public Session login(LoginRequest request, ClientInfo client) {
    String email = normalize(request.email());
    loginThrottle.check(email, client);
    Optional<User> user = users.findByEmail(email);
    boolean matches =
        passwordEncoder.matches(
            request.password(), user.map(User::getPasswordHash).orElse(dummyHash));
    if (user.isEmpty() || !matches) {
      audit.record(
          AuditEvent.LOGIN_FAILED,
          user.map(User::getId).orElse(null),
          Map.of("email", email),
          client.ip());
      throw new ApiException(
          HttpStatus.UNAUTHORIZED,
          ErrorCode.INVALID_CREDENTIALS,
          "Email or password is incorrect.");
    }
    return startSession(user.get(), client);
  }

  /** Not transactional itself: the rotation (and any reuse revocation) commits before a 401. */
  public Session refresh(String refreshToken, ClientInfo client) {
    return switch (tokens.rotate(refreshToken, client)) {
      case Rotated rotated -> {
        User user = users.findById(rotated.userId()).orElseThrow(AuthService::unauthenticated);
        yield new Session(user, tokens.issueAccessToken(user), rotated.refreshToken());
      }
      case Reused reused ->
          throw new ApiException(
              HttpStatus.UNAUTHORIZED,
              ErrorCode.SESSION_REVOKED,
              "Your session has ended. Please log in again.");
      case Invalid invalid -> throw unauthenticated();
    };
  }

  /** Safe when already signed out: an unknown or missing token is ignored. */
  public void logout(String refreshToken, ClientInfo client) {
    tokens
        .revokeSession(refreshToken)
        .ifPresent(userId -> audit.record(AuditEvent.LOGOUT, userId, Map.of(), client.ip()));
  }

  @Transactional(readOnly = true)
  public CurrentUserResponse currentUser(UUID userId) {
    return users.findById(userId).map(this::view).orElseThrow(AuthService::unauthenticated);
  }

  /** The signed-in user as the API shows them, with where they are in onboarding (T11). */
  public CurrentUserResponse view(User user) {
    return CurrentUserResponse.from(user, onboarding.status(user.getId()));
  }

  /** A user who has just registered: nothing linked or funded yet. */
  public CurrentUserResponse viewNew(User user) {
    return CurrentUserResponse.from(user, OnboardingStatus.NOT_STARTED);
  }

  private Session startSession(User user, ClientInfo client) {
    String refreshToken = tokens.startSession(user.getId(), client);
    return new Session(user, tokens.issueAccessToken(user), refreshToken);
  }

  private static String normalize(String email) {
    return email.trim().toLowerCase(Locale.ROOT);
  }

  private static ApiException emailTaken() {
    return new ApiException(
        HttpStatus.CONFLICT, ErrorCode.EMAIL_TAKEN, "An account with this email already exists.");
  }

  private static ApiException unauthenticated() {
    return new ApiException(
        HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Please log in to continue.");
  }
}
