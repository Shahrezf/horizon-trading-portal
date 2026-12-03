/**
 * Practice wallet funding: sandbox ACH from Unit to Alpaca, idempotent (FR-03). Task T11.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.wallet;
