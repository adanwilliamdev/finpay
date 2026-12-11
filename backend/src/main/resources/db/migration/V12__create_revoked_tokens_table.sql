-- Server-side list of revoked JWTs (filled on logout, keyed by the token's jti).
-- It used to live in memory, so every restart made logged-out tokens valid again and each
-- replica had its own list. A row only has to live until the token would have expired anyway;
-- TokenBlacklist purges expired rows periodically.
CREATE TABLE IF NOT EXISTS revoked_tokens (
    token_id   VARCHAR(100) PRIMARY KEY,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_revoked_tokens_expires_at ON revoked_tokens (expires_at);
