package com.group6.horizon.admin;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Makes {@code users.role} match {@code ADMIN_EMAILS} at startup and after a demo reset (FR-12).
 * Each change is audited (NFR-09). A role change reaches the browser with the next access token,
 * within 15 minutes, or at once after signing in again.
 *
 * <p>Runs after the demo seeder, so the demo account can be an admin too.
 */
@Component
@Order(100)
@EnableConfigurationProperties(AdminProperties.class)
public class AdminRoles implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(AdminRoles.class);

  private final AdminProperties props;
  private final JdbcTemplate jdbc;
  private final AuditLogService audit;

  public AdminRoles(AdminProperties props, JdbcTemplate jdbc, AuditLogService audit) {
    this.props = props;
    this.jdbc = jdbc;
    this.audit = audit;
  }

  @Override
  public void run(ApplicationArguments args) {
    try {
      apply();
    } catch (RuntimeException e) {
      log.error("Could not apply ADMIN_EMAILS", e);
    }
  }

  /** Promotes listed accounts and demotes unlisted admins. */
  @Transactional
  public void apply() {
    Set<String> admins =
        props.emails().stream()
            .map(e -> e.trim().toLowerCase(Locale.ROOT))
            .filter(e -> e.contains("@"))
            .collect(Collectors.toSet());
    List<Map<String, Object>> rows = jdbc.queryForList("SELECT id, email, role FROM users");
    for (Map<String, Object> row : rows) {
      UUID id = (UUID) row.get("id");
      String email = (String) row.get("email");
      boolean listed = admins.contains(email);
      String role = (String) row.get("role");
      if (listed && !"ADMIN".equals(role)) {
        change(id, email, "ADMIN", AuditEvent.ADMIN_ROLE_GRANTED);
      } else if (!listed && "ADMIN".equals(role)) {
        change(id, email, "TRADER", AuditEvent.ADMIN_ROLE_REVOKED);
      }
    }
  }

  private void change(UUID id, String email, String role, AuditEvent event) {
    jdbc.update("UPDATE users SET role = ?, updated_at = now() WHERE id = ?", role, id);
    audit.record(event, id, Map.of("email", email, "source", "ADMIN_EMAILS"), null);
    log.info("{} is now {}", email, role);
  }
}
