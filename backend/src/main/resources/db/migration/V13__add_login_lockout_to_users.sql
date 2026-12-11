-- Per-account brute-force protection (see LoginAttemptService). Stored in the database so the
-- counters survive restarts and are shared by every instance, unlike the per-IP in-memory limiter.
ALTER TABLE users ADD COLUMN failed_login_attempts INTEGER NOT NULL DEFAULT 0;
ALTER TABLE users ADD COLUMN lockout_until TIMESTAMP WITH TIME ZONE;
ALTER TABLE users ADD COLUMN last_failed_login_at TIMESTAMP WITH TIME ZONE;

ALTER TABLE users ADD CONSTRAINT chk_users_failed_login_attempts CHECK (failed_login_attempts >= 0);
