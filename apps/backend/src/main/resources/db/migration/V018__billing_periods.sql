-- Phase 7/8 foundation: tenant billing periods (consumption by period; invoicing deferred)

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.period.read', 'billing', 'read', 'View billing periods'),
    ('billing.period.manage', 'billing', 'manage', 'Create and update billing periods');

CREATE TABLE billing_periods (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id),
    name        VARCHAR(100) NOT NULL,
    start_date  DATE NOT NULL,
    end_date    DATE NOT NULL,
    status      VARCHAR(30) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_billing_periods_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_billing_periods_status CHECK (status IN ('OPEN', 'CLOSED'))
);

CREATE INDEX idx_billing_periods_tenant_dates
    ON billing_periods (tenant_id, start_date DESC);

ALTER TABLE billing_periods ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_periods FORCE ROW LEVEL SECURITY;

CREATE POLICY billing_periods_tenant_isolation ON billing_periods
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.period.read'
WHERE r.tenant_id IS NOT NULL
  AND r.code IN ('TENANT_ADMIN', 'TENANT_MEMBER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.period.manage'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );