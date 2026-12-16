-- FR-REP-004 partial: opt-in tenants and permission for national aggregate reporting

INSERT INTO permissions (code, module, action, description) VALUES
    ('report.national.read', 'report', 'read', 'View authorized national aggregate indicators across participating tenants');

ALTER TABLE tenants
    ADD COLUMN national_reporting_participant BOOLEAN NOT NULL DEFAULT TRUE;