-- Correlation ID of the HTTP request that wrote each audit entry (X-Correlation-ID header / "correlationId"
-- field of the JSON logs), so an audit row can be matched with the log lines of the same request and the
-- other way round. NULL for entries written outside a request (scheduled jobs, startup seeding) and for
-- rows that predate this migration.
--
-- Adding a nullable column is a metadata-only change and does not fire the append-only triggers of V16
-- (they guard UPDATE / DELETE / TRUNCATE): existing rows are left exactly as they were.
ALTER TABLE audit_logs ADD COLUMN correlation_id VARCHAR(64);

CREATE INDEX idx_audit_logs_correlation_id ON audit_logs (correlation_id) WHERE correlation_id IS NOT NULL;
