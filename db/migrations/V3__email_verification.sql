-- V3: email verification at sign-up (FR-01).
-- users.email_verified_at is NULL until the user opens the link we email them.
-- Accounts created before this migration are treated as verified, so nobody
-- already signed up is locked out.

ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ;

UPDATE users SET email_verified_at = created_at;

-- ---------------------------------------------------------------- email_verification_tokens
-- One row per verification email sent. Like refresh_sessions, only the SHA-256
-- hex digest of the 32-byte random token is stored. A token is single use
-- (used_at), expires after 24 hours, and sending a new one invalidates the
-- user's earlier unused tokens (invalidated_at). created_at also drives the
-- resend rate limit.
CREATE TABLE email_verification_tokens (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash     VARCHAR(64) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at     TIMESTAMPTZ NOT NULL,
    used_at        TIMESTAMPTZ,
    invalidated_at TIMESTAMPTZ,
    CONSTRAINT email_verification_tokens_token_hash_key    UNIQUE (token_hash),
    CONSTRAINT email_verification_tokens_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT email_verification_tokens_expiry_check      CHECK (expires_at > created_at)
);

CREATE INDEX email_verification_tokens_user_created_idx
    ON email_verification_tokens (user_id, created_at);
