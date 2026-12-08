package com.group6.horizon.admin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.group6.horizon.admin.dto.AuditEntry;
import com.group6.horizon.admin.dto.AuditPage;
import com.group6.horizon.admin.dto.DemoResetResult;
import com.group6.horizon.admin.dto.DemoStatus;
import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.common.ApiException;
import com.group6.horizon.common.ErrorCode;
import com.group6.horizon.demo.DemoAccountSeeder;
import com.group6.horizon.market.Decimals;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * The admin view of the audit log and the demo reset (FR-12, TC021, NFR-09). Read-only apart from
 * the reset, which rebuilds the demo account and nothing else, and is itself audited.
 */
@Service
public class AdminService {

  static final int MAX_PAGE_SIZE = 100;

  private static final TypeReference<Map<String, Object>> DETAIL = new TypeReference<>() {};

  private final JdbcTemplate jdbc;
  private final ObjectMapper objectMapper;
  private final DemoAccountSeeder demo;
  private final AdminRoles roles;
  private final AuditLogService audit;

  public AdminService(
      JdbcTemplate jdbc,
      ObjectMapper objectMapper,
      DemoAccountSeeder demo,
      AdminRoles roles,
      AuditLogService audit) {
    this.jdbc = jdbc;
    this.objectMapper = objectMapper;
    this.demo = demo;
    this.roles = roles;
    this.audit = audit;
  }

  /** Audit rows, newest first, optionally of one event type. */
  public AuditPage auditLog(String eventType, int page, int size) {
    if (page < 0) {
      throw ApiException.invalidField("page", "Page must be 0 or more.");
    }
    if (size < 1 || size > MAX_PAGE_SIZE) {
      throw ApiException.invalidField("size", "Size must be 1 to " + MAX_PAGE_SIZE + ".");
    }
    String type = eventType == null || eventType.isBlank() ? null : eventType.trim();
    if (type != null && Arrays.stream(AuditEvent.values()).noneMatch(e -> e.name().equals(type))) {
      throw ApiException.invalidField("type", "Unknown event type.");
    }
    String where = type == null ? "" : " WHERE a.event_type = ?";
    Object[] filter = type == null ? new Object[0] : new Object[] {type};

    Long total =
        jdbc.queryForObject("SELECT count(*) FROM audit_log a" + where, Long.class, filter);
    List<Object> args = new ArrayList<>(List.of(filter));
    args.add(size);
    args.add((long) page * size);
    List<AuditEntry> items =
        jdbc.query(
            "SELECT a.id, a.created_at, a.event_type, u.email, a.ip, a.detail::text AS detail"
                + " FROM audit_log a LEFT JOIN users u ON u.id = a.user_id"
                + where
                + " ORDER BY a.id DESC LIMIT ? OFFSET ?",
            (rs, i) -> entry(rs),
            args.toArray());
    return new AuditPage(items, page, size, total == null ? 0 : total);
  }

  public DemoStatus demoStatus() {
    String email = demo.email().orElse(null);
    boolean exists =
        email != null
            && Boolean.TRUE.equals(
                jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM users WHERE email = ?)", Boolean.class, email));
    return new DemoStatus(demo.configured(), email, exists);
  }

  /**
   * Deletes the demo account and builds it again with fresh history ending today. Its refresh
   * sessions go with it (NFR-03), so anyone signed in as the demo user is signed out. Audited as
   * ADMIN_DEMO_RESET.
   */
  public DemoResetResult resetDemo(UUID adminId, String ip) {
    if (!demo.configured()) {
      throw new ApiException(
          HttpStatus.CONFLICT,
          ErrorCode.DEMO_NOT_CONFIGURED,
          "The demo account is not set up on this server. Set DEMO_EMAIL and DEMO_PASSWORD.");
    }
    String adminEmail =
        jdbc.queryForList("SELECT email FROM users WHERE id = ?", String.class, adminId).stream()
            .findFirst()
            .orElse(null);
    DemoAccountSeeder.Result r = demo.rebuild();
    // The demo account may be an admin too
    roles.apply();

    Map<String, Object> detail = new HashMap<>();
    detail.put("demoEmail", demo.email().orElse(""));
    detail.put("trades", r.trades());
    detail.put("conversions", r.conversions());
    if (adminEmail != null) {
      detail.put("adminEmail", adminEmail);
    }
    // If the admin was the demo account, that row is gone now; keep the event anyway
    boolean adminStillExists =
        Boolean.TRUE.equals(
            jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM users WHERE id = ?)", Boolean.class, adminId));
    audit.record(AuditEvent.ADMIN_DEMO_RESET, adminStillExists ? adminId : null, detail, ip);

    return new DemoResetResult(
        demo.email().orElse(""), r.trades(), r.conversions(), Decimals.money(r.cash()));
  }

  private AuditEntry entry(ResultSet rs) throws SQLException {
    return new AuditEntry(
        rs.getLong("id"),
        rs.getTimestamp("created_at").toInstant(),
        rs.getString("event_type"),
        rs.getString("email"),
        rs.getString("ip"),
        detail(rs.getString("detail")));
  }

  private Map<String, Object> detail(String json) {
    if (json == null) {
      return Map.of();
    }
    try {
      return objectMapper.readValue(json, DETAIL);
    } catch (JsonProcessingException e) {
      return Map.of();
    }
  }
}
