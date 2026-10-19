/**
 * Trade engine: validation, single transaction, row locks, idempotency key, receipt (FR-06 to
 * FR-08). Task T13.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.trade;
