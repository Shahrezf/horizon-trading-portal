package com.group6.horizon.auth;

import com.group6.horizon.mail.OutgoingEmail;
import java.time.Duration;
import org.springframework.web.util.HtmlUtils;

/**
 * The forgot-password email (F4), in the same table-and-inline-style layout as {@link
 * VerificationEmail}, with a plain-text version and the practice-mode footer (NFR-08). The display
 * name is user input, so it is HTML-escaped.
 */
final class PasswordResetEmail {

  static final String SUBJECT = "Reset your Horizon password";

  private static final String DISCLAIMER =
      "Horizon is a practice-mode trading portal for a university project. No real money is"
          + " involved, and nothing on Horizon is financial advice.";

  private PasswordResetEmail() {}

  static OutgoingEmail build(
      String to, String displayName, String link, Duration ttl, String idempotencyKey) {
    String expiry = describe(ttl);
    return new OutgoingEmail(
        to,
        SUBJECT,
        html(HtmlUtils.htmlEscape(displayName), HtmlUtils.htmlEscape(link), expiry),
        text(displayName, link, expiry),
        idempotencyKey);
  }

  /** 1h -> "1 hour", 2h -> "2 hours", 30m -> "30 minutes". */
  static String describe(Duration ttl) {
    long minutes = ttl.toMinutes();
    if (minutes % 60 != 0) {
      return minutes + " minutes";
    }
    long hours = minutes / 60;
    return hours == 1 ? "1 hour" : hours + " hours";
  }

  private static String text(String name, String link, String expiry) {
    return """
        Hi %s,

        Someone asked to reset the password for your Horizon account. To choose a new \
        password, open this link:

        %s

        The link works once and expires in %s. Resetting your password signs you out on every \
        device. If you did not ask for this, you can ignore this email: your password stays \
        the same.

        The Horizon team

        --
        %s
        """
        .formatted(name, link, expiry, DISCLAIMER);
  }

  private static String html(String name, String link, String expiry) {
    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="color-scheme" content="light">
        <title>Reset your password</title>
        </head>
        <body style="margin:0;padding:0;background-color:#f1f5f9;">
        <div style="display:none;max-height:0;overflow:hidden;">Choose a new password for your \
        Horizon account.</div>
        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" \
        style="background-color:#f1f5f9;">
        <tr><td align="center" style="padding:32px 16px;">
        <table role="presentation" width="100%%" cellpadding="0" cellspacing="0" border="0" \
        style="max-width:560px;">
        <tr><td style="padding:0 8px 20px;font-family:Arial,Helvetica,sans-serif;font-size:22px;\
        font-weight:bold;color:#0f172a;letter-spacing:-0.3px;">\
        <span style="color:#2563eb;">&#9650;</span> Horizon</td></tr>
        <tr><td style="background-color:#ffffff;border:1px solid #e2e8f0;border-radius:12px;\
        padding:36px 32px;font-family:Arial,Helvetica,sans-serif;color:#0f172a;">
        <h1 style="margin:0 0 16px;font-size:22px;line-height:30px;font-weight:bold;">\
        Reset your password</h1>
        <p style="margin:0 0 16px;font-size:15px;line-height:24px;color:#334155;">Hi %s,</p>
        <p style="margin:0 0 28px;font-size:15px;line-height:24px;color:#334155;">Someone asked \
        to reset the password for your Horizon account. Choose a new one below.</p>
        <table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>\
        <td style="border-radius:8px;background-color:#2563eb;">\
        <a href="%s" target="_blank" style="display:inline-block;padding:13px 28px;\
        font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:bold;color:#ffffff;\
        text-decoration:none;border-radius:8px;">Choose a new password</a></td></tr></table>
        <p style="margin:28px 0 8px;font-size:13px;line-height:20px;color:#64748b;">\
        Or paste this link into your browser:</p>
        <p style="margin:0 0 24px;font-size:13px;line-height:20px;word-break:break-all;">\
        <a href="%s" target="_blank" style="color:#2563eb;">%s</a></p>
        <p style="margin:0;font-size:13px;line-height:20px;color:#64748b;">The link works once \
        and expires in %s. Resetting your password signs you out on every device. If you did not \
        ask for this, you can ignore this email: your password stays the same.</p>
        </td></tr>
        <tr><td style="padding:20px 8px 0;font-family:Arial,Helvetica,sans-serif;font-size:12px;\
        line-height:18px;color:#64748b;">%s</td></tr>
        </table>
        </td></tr>
        </table>
        </body>
        </html>
        """
        .formatted(name, link, link, link, expiry, DISCLAIMER);
  }
}
