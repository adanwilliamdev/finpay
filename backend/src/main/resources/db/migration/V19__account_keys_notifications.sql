ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
-- Accounts that already exist are not asked to verify retroactively.
UPDATE users SET email_verified = TRUE;

-- Single-use links (e-mail verification, password reset). Only the SHA-256 hash is stored.
CREATE TABLE account_tokens (
    id         VARCHAR(36) PRIMARY KEY,
    user_id    VARCHAR(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(20) NOT NULL CHECK (type IN ('VERIFY_EMAIL', 'RESET_PASSWORD')),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_account_tokens_user ON account_tokens (user_id, type);

CREATE TABLE wallet_keys (
    id         VARCHAR(36) PRIMARY KEY,
    wallet_id  VARCHAR(36) NOT NULL REFERENCES wallets (id) ON DELETE CASCADE,
    type       VARCHAR(20) NOT NULL CHECK (type IN ('EMAIL', 'DOCUMENT', 'RANDOM')),
    key_value  VARCHAR(255) NOT NULL UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_wallet_keys_wallet ON wallet_keys (wallet_id);

CREATE TABLE notifications (
    id         VARCHAR(36) PRIMARY KEY,
    user_id    VARCHAR(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type       VARCHAR(30) NOT NULL,
    amount     NUMERIC(19, 2) NOT NULL,
    actor_name VARCHAR(100) NOT NULL,
    read_at    TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at DESC);
