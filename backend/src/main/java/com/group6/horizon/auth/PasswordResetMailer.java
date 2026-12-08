package com.group6.horizon.auth;

import com.group6.horizon.auth.PasswordResetService.PasswordResetEmailRequested;
import com.group6.horizon.mail.EmailSender;
import com.group6.horizon.mail.OutgoingEmail;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends the reset email once the token is committed (F4). A failed send is logged and swallowed:
 * the response is 202 either way, and the user can ask again. The raw token is never logged.
 */
@Component
class PasswordResetMailer {

  private static final Logger log = LoggerFactory.getLogger(PasswordResetMailer.class);

  private final EmailSender sender;
  private final PasswordResetProperties properties;

  PasswordResetMailer(EmailSender sender, PasswordResetProperties properties) {
    this.sender = sender;
    this.properties = properties;
  }

  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  void onPasswordResetEmailRequested(PasswordResetEmailRequested request) {
    String base = properties.linkBaseUrl();
    String link =
        (base.endsWith("/") ? base.substring(0, base.length() - 1) : base)
            + "/reset-password?token="
            + URLEncoder.encode(request.rawToken(), StandardCharsets.UTF_8);
    OutgoingEmail email =
        PasswordResetEmail.build(
            request.email(),
            request.displayName(),
            link,
            properties.tokenTtl(),
            "password-reset/" + request.tokenId());
    try {
      sender.send(email);
    } catch (RuntimeException e) {
      log.warn("Password reset email for user {} was not sent", request.userId(), e);
    }
  }
}
