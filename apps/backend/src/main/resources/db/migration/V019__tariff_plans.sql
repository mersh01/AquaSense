-- Phase 8 foundation: versioned tariff plans with linear rules

INSERT INTO permissions (code, module, action, description) VALUES
    ('tariff.read', 'billing', 'read', 'View tariff plans'),
    ('tariff.manage', 'billing', 'manage', 'Create and update tariff plans');

UPDATE tenant_settings
SET setting_value = setting_value || '{"deviceOfflineThresholdHours": 72}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'deviceOfflineThresholdHours');

CREATE TABLE tariff_plans (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    name            VARCHAR(150) NOT NULL,
    code            VARCHAR(100) NOT NULL,
    description     TEXT,
    effective_from  TIMESTAMPTZ NOT NULL,
    effective_until TIMESTAMPTZ,
    status          VARCHAR(30) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tariff_plans_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT chk_tariff_plans_status CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE'))
);

CREATE TABLE tariff_rules (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants (id),
    tariff_plan_id   UUID NOT NULL REFERENCES tariff_plans (id) ON DELETE CASCADE,
    minimum_usage    NUMERIC(20, 6),
    maximum_usage    NUMERIC(20, 6),
    unit_price       NUMERIC(20, 6) NOT NULL,
    fixed_charge     NUMERIC(20, 6) NOT NULL DEFAULT 0,
    calculation_type VARCHAR(50) NOT NULL DEFAULT 'LINEAR',
    CONSTRAINT chk_tariff_rules_calculation CHECK (calculation_type IN ('LINEAR')),
    CONSTRAINT fk_tariff_rules_plan
        FOREIGN KEY (tariff_plan_id) REFERENCES tariff_plans (id) ON DELETE CASCADE
);

CREATE INDEX idx_tariff_plans_tenant_effective
    ON tariff_plans (tenant_id, effective_from DESC);

ALTER TABLE tariff_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE tariff_plans FORCE ROW LEVEL SECURITY;

CREATE POLICY tariff_plans_tenant_isolation ON tariff_plans
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE tariff_rules ENABLE ROW LEVEL SECURITY;
ALTER TABLE tariff_rules FORCE ROW LEVEL SECURITY;

CREATE POLICY tariff_rules_tenant_isolation ON tariff_rules
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'tariff.read'
WHERE r.tenant_id IS NOT NULL
  AND r.code IN ('TENANT_ADMIN', 'TENANT_MEMBER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'tariff.manage'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );