package com.group6.horizon.admin;

import com.group6.horizon.admin.dto.AuditPage;
import com.group6.horizon.admin.dto.DemoResetResult;
import com.group6.horizon.admin.dto.DemoStatus;
import com.group6.horizon.common.ClientInfo;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Admin endpoints from docs/openapi.yaml (FR-12). {@code SecurityConfig} lets only the ADMIN role
 * in; a trader gets 403 FORBIDDEN, audited (TC028).
 */
@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

  private final AdminService admin;

  public AdminController(AdminService admin) {
    this.admin = admin;
  }

  /** TC021: trade, security and admin events, newest first. */
  @GetMapping("/audit")
  public AuditPage auditLog(
      @RequestParam(required = false) String type,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "50") int size) {
    return admin.auditLog(type, page, size);
  }

  @GetMapping("/demo")
  public DemoStatus demoStatus() {
    return admin.demoStatus();
  }

  @PostMapping("/demo/reset")
  public DemoResetResult resetDemo(@AuthenticationPrincipal Jwt jwt, HttpServletRequest request) {
    return admin.resetDemo(UUID.fromString(jwt.getSubject()), ClientInfo.from(request).ip());
  }
}
