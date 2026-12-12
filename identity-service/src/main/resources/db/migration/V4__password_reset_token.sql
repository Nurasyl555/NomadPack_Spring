-- Одноразовые токены сброса пароля. В базе только SHA-256 хеш токена, сам токен знает лишь получатель письма.
CREATE TABLE password_reset_token (
    id         UUID PRIMARY KEY,
    account_id UUID        NOT NULL REFERENCES account (id) ON DELETE CASCADE,
    token_hash CHAR(64)    NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_password_reset_account ON password_reset_token (account_id, created_at);
