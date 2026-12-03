package com.group6.horizon.mail;

/**
 * One email to one recipient, with an HTML body and a plain-text alternative. {@code
 * idempotencyKey} lets the provider drop a duplicate when a send is retried.
 */
public record OutgoingEmail(
    String to, String subject, String html, String text, String idempotencyKey) {}
