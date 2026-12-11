-- Rotating refresh tokens (opaque, random). Only the SHA-256 hash is stored, so a database leak
-- does not hand out usable sessions.
--
-- Every login starts a "family". Each refresh marks the presented token as used (revoked_at) and
-- issues a new one in the same family. Presenting an already-used token means it was copied, so
-- RefreshTokenService revokes the whole family (reuse detection).
--
-- family_started_at caps the total session length no matter how often it is refreshed.
CREATE TABLE refresh_tokens (
    id                VARCHAR(36) PRIMARY KEY,
    token_hash        VARCHAR(64) NOT NULL UNIQUE,
    user_id           VARCHAR(36) NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id         VARCHAR(36) NOT NULL,
    family_started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at        TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at        TIMESTAMP WITH TIME ZONE,
    created_at        TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);
