package com.group6.horizon.auth;

import com.group6.horizon.mail.OutgoingEmail;
import java.time.Duration;
import org.springframework.web.util.HtmlUtils;

/**
 * The verification email (FR-01): an HTML version built from tables and inline styles, which is
 * what mail clients render reliably, and a plain-text version. The footer carries the practice-mode
 * disclaimer (NFR-08). The display name is user input, so it is HTML-escaped.
 */
final class VerificationEmail {

  static final String SUBJECT = "Confirm your email for Horizon";

  private static final String DISCLAIMER =
      "Horizon is a practice-mode trading portal for a university project. No real money is"
          + " involved, and nothing on Horizon is financial advice.";

  private VerificationEmail() {}

  static OutgoingEmail build(
      String to, String displayName, String link, Duration ttl, String idempotencyKey) {
    String hours = ttl.toHours() == 1 ? "1 hour" : ttl.toHours() + " hours";
    return new OutgoingEmail(
        to,
        SUBJECT,
        html(HtmlUtils.htmlEscape(displayName), HtmlUtils.htmlEscape(link), hours),
        text(displayName, link, hours),
        idempotencyKey);
  }

  private static String text(String name, String link, String hours) {
    return """
        Hi %s,

        Welcome to Horizon. Please confirm your email address by opening this link:

        %s

        The link works once and expires in %s. If you did not create a Horizon account, you can \
        ignore this email.

        The Horizon team

        --
        %s
        """
        .formatted(name, link, hours, DISCLAIMER);
  }

  private static String html(String name, String link, String hours) {
    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
        <meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <meta name="color-scheme" content="light">
        <title>Confirm your email</title>
        </head>
        <body style="margin:0;padding:0;background-color:#f1f5f9;">
        <div style="display:none;max-height:0;overflow:hidden;">Confirm your email to finish \
        setting up your Horizon account.</div>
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
        Confirm your email</h1>
        <p style="margin:0 0 16px;font-size:15px;line-height:24px;color:#334155;">Hi %s,</p>
        <p style="margin:0 0 28px;font-size:15px;line-height:24px;color:#334155;">Welcome to \
        Horizon. Confirm your email address to finish setting up your account.</p>
        <table role="presentation" cellpadding="0" cellspacing="0" border="0"><tr>\
        <td style="border-radius:8px;background-color:#2563eb;">\
        <a href="%s" target="_blank" style="display:inline-block;padding:13px 28px;\
        font-family:Arial,Helvetica,sans-serif;font-size:15px;font-weight:bold;color:#ffffff;\
        text-decoration:none;border-radius:8px;">Verify my email</a></td></tr></table>
        <p style="margin:28px 0 8px;font-size:13px;line-height:20px;color:#64748b;">\
        Or paste this link into your browser:</p>
        <p style="margin:0 0 24px;font-size:13px;line-height:20px;word-break:break-all;">\
        <a href="%s" target="_blank" style="color:#2563eb;">%s</a></p>
        <p style="margin:0;font-size:13px;line-height:20px;color:#64748b;">The link works once \
        and expires in %s. If you did not create a Horizon account, you can ignore this email.</p>
        </td></tr>
        <tr><td style="padding:20px 8px 0;font-family:Arial,Helvetica,sans-serif;font-size:12px;\
        line-height:18px;color:#64748b;">%s</td></tr>
        </table>
        </td></tr>
        </table>
        </body>
        </html>
        """
        .formatted(name, link, link, link, hours, DISCLAIMER);
  }
}
