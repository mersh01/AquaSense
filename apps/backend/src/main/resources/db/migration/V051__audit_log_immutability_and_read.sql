-- FR-AUD-002: Protect audit_logs from ordinary update and deletion + audit.log.read permission

INSERT INTO permissions (code, module, action, description) VALUES
    ('audit.log.read', 'audit', 'read', 'View tenant audit log records');

CREATE OR REPLACE FUNCTION prevent_audit_log_modification()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'audit_logs records are immutable and cannot be %', TG_OP
        USING ERRCODE = '42501';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_audit_logs_immutable
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW
    EXECUTE FUNCTION prevent_audit_log_modification();
