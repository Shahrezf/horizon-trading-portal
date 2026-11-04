package com.group6.horizon.auth;

import com.group6.horizon.auth.AuthService.Session;
import com.group6.horizon.auth.dto.CurrentUserResponse;
import com.group6.horizon.auth.dto.LoginRequest;
import com.group6.horizon.auth.dto.RegisterRequest;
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

  public AuthController(AuthService auth, CookieService cookies) {
    this.auth = auth;
    this.cookies = cookies;
  }

  @PostMapping("/register")
  public ResponseEntity<CurrentUserResponse> register(
      @Valid @RequestBody RegisterRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Session session = auth.register(body, ClientInfo.from(request));
    cookies.setSession(response, session.accessToken(), session.refreshToken());
    return ResponseEntity.status(HttpStatus.CREATED).body(CurrentUserResponse.from(session.user()));
  }

  @PostMapping("/login")
  public CurrentUserResponse login(
      @Valid @RequestBody LoginRequest body,
      HttpServletRequest request,
      HttpServletResponse response) {
    Session session = auth.login(body, ClientInfo.from(request));
    cookies.setSession(response, session.accessToken(), session.refreshToken());
    return CurrentUserResponse.from(session.user());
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

  /** Identity comes only from the verified access token, never from the request. */
  @GetMapping("/me")
  public CurrentUserResponse me(@AuthenticationPrincipal Jwt jwt) {
    return auth.currentUser(UUID.fromString(jwt.getSubject()));
  }
}
