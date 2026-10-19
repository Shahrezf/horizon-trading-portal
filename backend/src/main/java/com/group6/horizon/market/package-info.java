/**
 * CoinGecko client, Caffeine TTL cache, price_snapshots fallback, stale flag (FR-05, NFR-05). Task
 * T9.
 *
 * <p>Layout: controller (HTTP only, no business logic), service (rules, unit tested without HTTP),
 * repository (Spring Data JPA), dto (request/response records with Bean Validation).
 */
package com.group6.horizon.market;
