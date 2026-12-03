/**
 * Outgoing email (FR-01 verification emails). {@link com.group6.horizon.mail.EmailSender} hides the
 * transport: SMTP locally (Mailpit catches everything) and the Resend HTTPS API when deployed,
 * because Render's free tier blocks outbound SMTP ports.
 */
package com.group6.horizon.mail;
