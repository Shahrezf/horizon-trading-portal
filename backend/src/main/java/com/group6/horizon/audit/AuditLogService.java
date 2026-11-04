package com.group6.horizon.audit;

import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes audit_log rows (NFR-09). */
@Service
public class AuditLogService {

  private final AuditLogRepository repository;

  public AuditLogService(AuditLogRepository repository) {
    this.repository = repository;
  }

  /**
   * Records an event in its own transaction, so the row is kept even when the caller's work rolls
   * back (a failed login, a rejected refresh). {@code userId} is null when no user is known.
   */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void record(AuditEvent event, UUID userId, Map<String, Object> detail, String ip) {
    repository.save(new AuditLog(userId, event, detail, ip));
  }
}
