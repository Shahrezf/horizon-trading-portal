package com.group6.horizon.auth;

import java.util.Map;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Issues the CSRF cookie. The frontend API client calls this once before its first state-changing
 * request (NFR-02). Reading the token is what makes Spring write the cookie.
 */
@RestController
@RequestMapping("/api/v1/auth")
public class CsrfController {

  @GetMapping("/csrf")
  public Map<String, String> csrf(CsrfToken token) {
    return Map.of("headerName", token.getHeaderName(), "token", token.getToken());
  }
}
