package com.group6.horizon.auth;

import com.group6.horizon.auth.AuthService.Session;
import com.group6.horizon.auth.dto.ChangePasswordRequest;
import com.group6.horizon.auth.dto.CurrentUserResponse;
import com.group6.horizon.auth.dto.ForgotPasswordRequest;
import com.group6.horizon.auth.dto.LoginRequest;
import com.group6.horizon.auth.dto.RegisterRequest;
import com.group6.horizon.auth.dto.ResetPasswordRequest;
import com.group6.horizon.auth.dto.UpdateProfileRequest;
import com.group6.horizon.auth.dto.VerifyEmailRequest;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ClientInfo;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Auth endpoints from docs/openapi.yaml. HTTP only; the rules live in {@link AuthService}. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

  private final AuthService auth;
  private final CookieService cookies;
  private final EmailVerificationService verification;
  private final PasswordResetService passwordReset;

  public AuthController(
      AuthService auth,
      CookieService cookies,
      EmailVerificationService verification,
      PasswordResetService passwordReset) {
    this.auth = auth;
    this.cookies = cookies;
    this.verification = verification;
    this.passwordReset = passwordReset;
  }

  @PostMapping("/register")
  public ResponseEntity<CurrentUserResponse> register(
      @Valid @RequestBody RegisterRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Session session = auth.register(body, ClientInfo.from(request));
    cookies.setSession(response, session.accessToken(), session.refreshToken());
    return ResponseEntity.status(HttpStatus.CREATED).body(auth.viewNew(session.user()));
  }

  @PostMapping("/login")
  public CurrentUserResponse login(
      @Valid @RequestBody LoginRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Session session = auth.login(body, ClientInfo.from(request));
    cookies.setSession(response, session.accessToken(), session.refreshToken());
    return auth.view(session.user());
  }

  @PostMapping("/refresh")
  public ResponseEntity<Void> refresh(
      @CookieValue(name = CookieService.REFRESH_COOKIE, required = false) String refreshToken,
      HttpServletRequest request,
      HttpServletResponse response) {
    try {
      Session session = auth.refresh(refreshToken, ClientInfo.from(request));
      cookies.setSession(response, session.accessToken(), session.refreshToken());
      return ResponseEntity.noContent().build();
    } catch (ApiException e) {
      cookies.clear(response);
      throw e;
    }
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @CookieValue(name = CookieService.REFRESH_COOKIE, required = false) String refreshToken,
      HttpServletRequest request,
      HttpServletResponse response) {
    auth.logout(refreshToken, ClientInfo.from(request));
    cookies.clear(response);
    return ResponseEntity.noContent().build();
  }

  /** Public: the emailed token is the credential, so the link works in any browser. */
  @PostMapping("/verify-email")
  public ResponseEntity<Void> verifyEmail(
      @Valid @RequestBody VerifyEmailRequest body, HttpServletRequest request) {
    verification.verify(body.token(), ClientInfo.from(request));
    return ResponseEntity.noContent().build();
  }

  /** Sends a fresh link to the signed-in user. Identity comes only from the access token. */
  @PostMapping("/verify-email/resend")
  public ResponseEntity<Void> resendVerificationEmail(@AuthenticationPrincipal Jwt jwt) {
    verification.resend(UUID.fromString(jwt.getSubject()));
    return ResponseEntity.noContent().build();
  }

  /** Public. Always 202, so the response never says whether the email has an account (F4). */
  @PostMapping("/password/forgot")
  public ResponseEntity<Void> forgotPassword(
      @Valid @RequestBody ForgotPasswordRequest body, HttpServletRequest request) {
    passwordReset.requestReset(body.email(), ClientInfo.from(request));
    return ResponseEntity.accepted().build();
  }

  /** Public: the emailed token is the credential. Signs out every device; does not sign in. */
  @PostMapping("/password/reset")
  public ResponseEntity<Void> resetPassword(
      @Valid @RequestBody ResetPasswordRequest body, HttpServletRequest request) {
    passwordReset.reset(body.token(), body.newPassword(), ClientInfo.from(request));
    return ResponseEntity.noContent().build();
  }

  /** Identity comes only from the verified access token, never from the request. */
  @GetMapping("/me")
  public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
    return auth.currentUser(UUID.fromString(jwt.getSubject()));
  }

  /** Settings: change the display name (F5). */
  @PatchMapping("/me")
  public CurrentUserResponse updateProfile(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody UpdateProfileRequest body,
      HttpServletRequest request) {
    return auth.updateProfile(UUID.fromString(jwt.getSubject()), body, ClientInfo.from(request));
  }

  /** The guided tour was finished or skipped (G10). Safe to repeat. */
  @PostMapping("/me/tour")
  public CurrentUserResponse markTourSeen(@AuthenticationPrincipal Jwt jwt) {
    return auth.markTourSeen(UUID.fromString(jwt.getSubject()));
  }

  /** Settings: change the password (F5). Other devices are signed out; this one stays in. */
  @PostMapping("/password")
  public ResponseEntity<Void> changePassword(
      @AuthenticationPrincipal Jwt jwt,
      @Valid @RequestBody ChangePasswordRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Session session =
        auth.changePassword(UUID.fromString(jwt.getSubject()), body, ClientInfo.from(request));
    cookies.setSession(response, session.accessToken(), session.refreshToken());
    return ResponseEntity.noContent().build();
  }

  /** Settings: sign out of every device, this one included (F5). */
  @PostMapping("/logout-all")
  public ResponseEntity<Void> logoutAll(
      @AuthenticationPrincipal Jwt jwt, HttpServletRequest request, HttpServletResponse response) {
    auth.logoutAll(UUID.fromString(jwt.getSubject()), ClientInfo.from(request));
    cookies.clear(response);
    return ResponseEntity.noContent().build();
  }
}
