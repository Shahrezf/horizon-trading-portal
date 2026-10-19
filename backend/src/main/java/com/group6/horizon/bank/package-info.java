/**
 * Plaid Sandbox link-token creation and public-token exchange; encrypted access token (FR-02,
 * NFR-04). Task T11.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.bank;
