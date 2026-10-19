/**
 * audit_log writes for trades and security events (NFR-09). Task T16.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.audit;
