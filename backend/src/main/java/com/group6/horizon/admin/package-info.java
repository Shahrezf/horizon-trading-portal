/**
 * Admin tools (FR-12): the audit log view and the demo data reset. Every endpoint needs the ADMIN
 * role ({@code SecurityConfig}); anyone else gets a 403 that is audited as FORBIDDEN (TC028).
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules), dto (response records).
 */
package com.group6.horizon.admin;
