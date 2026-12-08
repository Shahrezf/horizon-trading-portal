-- V8: forgot password (F4, FR-01, NFR-03).
-- One row per reset email sent. Like email_verification_tokens, only the SHA-256
-- hex digest of the 32-byte random token is stored. A token is single use
-- (used_at), expires after 1 hour, and sending a new one invalidates the user's
-- earlier unused tokens (invalidated_at). Requests for unknown emails write no
-- row here; the per-email and per-IP limits count PASSWORD_RESET_REQUESTED
-- rows in audit_log instead, so known and unknown emails behave the same.
CREATE TABLE password_reset_tokens (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash     VARCHAR(64) NOT NULL,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at     TIMESTAMPTZ NOT NULL,
    used_at        TIMESTAMPTZ,
    invalidated_at TIMESTAMPTZ,
    CONSTRAINT password_reset_tokens_token_hash_key    UNIQUE (token_hash),
    CONSTRAINT password_reset_tokens_token_hash_format CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT password_reset_tokens_expiry_check      CHECK (expires_at > created_at)
);

CREATE INDEX password_reset_tokens_user_created_idx
    ON password_reset_tokens (user_id, created_at);
