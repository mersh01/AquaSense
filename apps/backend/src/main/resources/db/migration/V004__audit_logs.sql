-- Audit trail for sensitive platform and tenant operations (FR-AUD-001 baseline)

CREATE TABLE audit_logs (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID REFERENCES tenants (id),
    actor_user_id       UUID,
    action              VARCHAR(150) NOT NULL,
    resource_type       VARCHAR(100) NOT NULL,
    resource_id         UUID,
    organization_unit_id UUID,
    old_values          JSONB,
    new_values          JSONB,
    ip_address          INET,
    correlation_id      VARCHAR(150),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_audit_logs_tenant_created ON audit_logs (tenant_id, created_at DESC);
CREATE INDEX idx_audit_logs_resource ON audit_logs (resource_type, resource_id);