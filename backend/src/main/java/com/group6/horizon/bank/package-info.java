/**
 * Unit sandbox bank account and Alpaca sandbox brokerage account, opened and linked over ACH
 * (FR-02, NFR-04). Provider credentials stay on the server. Task T11.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.bank;
