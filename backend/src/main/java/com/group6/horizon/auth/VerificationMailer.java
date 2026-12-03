package com.group6.horizon.auth;

import com.group6.horizon.audit.AuditEvent;
import com.group6.horizon.audit.AuditLogService;
import com.group6.horizon.auth.EmailVerificationService.VerificationEmailRequested;
import com.group6.horizon.mail.EmailSender;
import com.group6.horizon.mail.OutgoingEmail;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the verification email once the token is committed. A failed send is logged and swallowed:
 * the account stays, and the user can press "Resend email". The raw token is never logged.
 */
@Component
class VerificationMailer {

  private static final Logger log = LoggerFactory.getLogger(VerificationMailer.class);

  private final EmailSender sender;
  private final AuditLogService audit;
  private final EmailVerificationProperties properties;

  VerificationMailer(
      EmailSender sender, AuditLogService audit, EmailVerificationProperties properties) {
    this.sender = sender;
    this.audit = audit;
    this.properties = properties;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onVerificationEmailRequested(VerificationEmailRequested request) {
    String link =
        stripTrailingSlash(properties.linkBaseUrl())
            + "/verify-email?token="
            + URLEncoder.encode(request.rawToken(), StandardCharsets.UTF_8);
    OutgoingEmail email =
        VerificationEmail.build(
            request.email(),
            request.displayName(),
            link,
            properties.tokenTtl(),
            "email-verification/" + request.tokenId());
    try {
      sender.send(email);
      audit.record(
          AuditEvent.EMAIL_VERIFICATION_SENT,
          request.userId(),
          Map.of("tokenId", request.tokenId().toString()),
          null);
    } catch (RuntimeException e) {
      log.warn("Verification email for user {} was not sent", request.userId(), e);
    }
  }

  private static String stripTrailingSlash(String url) {
    return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
  }
}
