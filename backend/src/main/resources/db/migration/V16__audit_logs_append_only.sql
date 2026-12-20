-- audit_logs is an append-only trail: rows are inserted and read, never changed or removed.
-- Until now any statement the application's database user could run (a bug, a leaked
-- credential, a careless manual fix) could rewrite history. These triggers make UPDATE, DELETE
-- and TRUNCATE fail for everyone, including that user.
--
-- A superuser or the table owner can still DROP the triggers; for a guarantee that holds even
-- against the application's credentials, also run the application with a role that only has
-- SELECT and INSERT on audit_logs (see "Auditoria e integridade" in the README).
CREATE OR REPLACE FUNCTION audit_logs_reject_change() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs is append-only: % is not allowed', TG_OP
        USING ERRCODE = 'restrict_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_no_update_delete
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION audit_logs_reject_change();

CREATE TRIGGER trg_audit_logs_no_truncate
    BEFORE TRUNCATE ON audit_logs
    FOR EACH STATEMENT EXECUTE FUNCTION audit_logs_reject_change();
