-- V1: baseline. Establishes the Flyway history table and shared extensions.
-- The core schema (users, refresh_sessions, linked_accounts, portfolios,
-- holdings, trades, audit_log, price_snapshots) is task T3 and arrives as V2+.
-- See db/README.md for conventions.

CREATE EXTENSION IF NOT EXISTS pgcrypto; -- gen_random_uuid(), digest() for token hashes
