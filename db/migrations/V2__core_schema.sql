-- V2: core auth schema (T3). users, refresh_sessions, audit_log.
-- Supports FR-01 (accounts), NFR-03 (refresh rotation + reuse detection) and
-- NFR-09 (security audit trail). The remaining v1 tables (linked_accounts,
-- portfolios, deposits, holdings, trades, price_snapshots) arrive as V3+.
-- See db/README.md for conventions.

-- ---------------------------------------------------------------- users
-- Email is stored lowercased (the app normalises it); the CHECK keeps the
-- unique constraint case-insensitive without needing the citext extension.
CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    email         VARCHAR(254) NOT NULL,
    password_hash VARCHAR(100) NOT NULL, -- BCrypt; never the raw password
    display_name  VARCHAR(50)  NOT NULL,
    role          VARCHAR(16)  NOT NULL DEFAULT 'TRADER',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT users_email_key       UNIQUE (email),
    CONSTRAINT users_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT users_role_check      CHECK (role IN ('TRADER', 'ADMIN')),
    CONSTRAINT users_display_name_not_blank CHECK (length(btrim(display_name)) > 0)
);

-- ---------------------------------------------------------------- refresh_sessions
-- One row per issued refresh token. Only the SHA-256 hex digest is stored.
-- Rotation sets used_at + replaced_by on the old row and inserts a new row in
-- the same family_id. Presenting a used or revoked token revokes the family.
CREATE TABLE refresh_sessions (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id   UUID        NOT NULL,
    token_hash  VARCHAR(64) NOT NULL,
    expires_at  TIMESTAMPTZ NOT NULL,
    used_at     TIMESTAMPTZ,
    revoked_at  TIMESTAMPTZ,
    replaced_by UUID        REFERENCES refresh_sessions (id) ON DELETE SET NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    user_agent  VARCHAR(512),
    ip          VARCHAR(45), -- fits a textual IPv6 address
    CONSTRAINT refresh_sessions_token_hash_key    UNIQUE (token_hash),
    CONSTRAINT refresh_sessions_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT refresh_sessions_expiry_check      CHECK (expires_at > created_at)
);

CREATE INDEX refresh_sessions_user_id_idx   ON refresh_sessions (user_id);
CREATE INDEX refresh_sessions_family_id_idx ON refresh_sessions (family_id);

-- ---------------------------------------------------------------- audit_log
-- Security events and (later) trades. user_id is nullable: failed logins and
-- CSRF rejects may have no known user, and rows outlive a deleted user.
CREATE TABLE audit_log (
    id         BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    UUID        REFERENCES users (id) ON DELETE SET NULL,
    event_type VARCHAR(64) NOT NULL,
    detail     JSONB       NOT NULL DEFAULT '{}'::jsonb,
    ip         VARCHAR(45),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT audit_log_event_type_format CHECK (event_type ~ '^[A-Z][A-Z0-9_]*$')
);

CREATE INDEX audit_log_created_at_idx ON audit_log (created_at);
