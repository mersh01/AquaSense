-- FR-CUS-005 partial: optional maker-checker on service connection status changes

INSERT INTO permissions (code, module, action, description) VALUES
    ('connection.status.approve', 'connection', 'approve', 'Approve pending service connection status changes');

CREATE TABLE service_connection_status_change_requests (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    connection_id       UUID NOT NULL,
    from_status         VARCHAR(30) NOT NULL,
    to_status           VARCHAR(30) NOT NULL,
    status              VARCHAR(30) NOT NULL,
    notes               TEXT,
    requested_by_user_id UUID NOT NULL,
    requested_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_by_user_id  UUID,
    decided_at          TIMESTAMPTZ,
    decision_reason     TEXT,
    CONSTRAINT fk_conn_status_change_connection
        FOREIGN KEY (tenant_id, connection_id)
        REFERENCES service_connections (tenant_id, id),
    CONSTRAINT chk_conn_status_change_request_status
        CHECK (status IN ('PENDING', 'APPLIED', 'REJECTED'))
);

CREATE INDEX idx_conn_status_change_pending
    ON service_connection_status_change_requests (tenant_id, status, requested_at DESC)
    WHERE status = 'PENDING';

CREATE INDEX idx_conn_status_change_connection
    ON service_connection_status_change_requests (tenant_id, connection_id, requested_at DESC);

ALTER TABLE service_connection_status_change_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_connection_status_change_requests FORCE ROW LEVEL SECURITY;

CREATE POLICY service_connection_status_change_requests_isolation
    ON service_connection_status_change_requests
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

UPDATE tenant_settings
SET setting_value = setting_value || '{"connectionStatusChangesRequireApproval": false}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'connectionStatusChangesRequireApproval');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'connection.status.approve'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );