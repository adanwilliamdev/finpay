-- Timestamps become TIMESTAMPTZ so they map to java.time.Instant and no longer depend on the
-- time zone of the JVM or of the database session (the reversal window compares them to "now").
--
-- ASSUMPTION: existing values were written in UTC. That holds when the JVM ran in UTC (the
-- Docker image does) and CURRENT_TIMESTAMP ran in a UTC session. If your data was written in
-- another zone, replace 'UTC' below with that zone (e.g. 'America/Sao_Paulo') BEFORE migrating.
ALTER TABLE users            ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC',
                             ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';
ALTER TABLE wallets          ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC',
                             ALTER COLUMN updated_at TYPE TIMESTAMPTZ USING updated_at AT TIME ZONE 'UTC';
ALTER TABLE transactions     ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE audit_logs       ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
ALTER TABLE idempotency_keys ALTER COLUMN created_at TYPE TIMESTAMPTZ USING created_at AT TIME ZONE 'UTC';
