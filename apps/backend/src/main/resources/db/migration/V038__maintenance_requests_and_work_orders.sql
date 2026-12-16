-- Phase 14: maintenance requests and work orders (FR-MNT-001 / FR-MNT-003 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('maintenance.request.read', 'maintenance', 'read', 'View maintenance requests'),
    ('maintenance.request.create', 'maintenance', 'create', 'Create maintenance requests'),
    ('maintenance.request.manage', 'maintenance', 'manage', 'Update maintenance requests'),
    ('maintenance.workorder.read', 'maintenance', 'read', 'View work orders'),
    ('maintenance.workorder.manage', 'maintenance', 'manage', 'Create and update work orders');

CREATE TABLE maintenance_requests (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id             UUID NOT NULL REFERENCES tenants (id),
    device_id             UUID,
    service_connection_id UUID,
    reported_by           UUID NOT NULL,
    issue_type            VARCHAR(100) NOT NULL,
    description           TEXT NOT NULL,
    priority              VARCHAR(30) NOT NULL,
    status                VARCHAR(30) NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_maintenance_requests_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_maintenance_requests_priority CHECK (
        priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')
    ),
    CONSTRAINT chk_maintenance_requests_status CHECK (
        status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CANCELLED')
    ),
    CONSTRAINT chk_maintenance_requests_target CHECK (
        device_id IS NOT NULL OR service_connection_id IS NOT NULL
    )
);

CREATE INDEX idx_maintenance_requests_tenant_status ON maintenance_requests (tenant_id, status);
CREATE INDEX idx_maintenance_requests_tenant_connection ON maintenance_requests (tenant_id, service_connection_id);
CREATE INDEX idx_maintenance_requests_tenant_device ON maintenance_requests (tenant_id, device_id);

CREATE TABLE work_orders (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    maintenance_request_id  UUID NOT NULL,
    assigned_to             UUID,
    organization_unit_id    UUID NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    scheduled_at            TIMESTAMPTZ,
    completed_at            TIMESTAMPTZ,
    notes                   TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_work_orders_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_work_orders_request FOREIGN KEY (tenant_id, maintenance_request_id)
        REFERENCES maintenance_requests (tenant_id, id),
    CONSTRAINT chk_work_orders_status CHECK (
        status IN ('SCHEDULED', 'ASSIGNED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED')
    )
);

CREATE INDEX idx_work_orders_tenant_request ON work_orders (tenant_id, maintenance_request_id);
CREATE INDEX idx_work_orders_tenant_assignee ON work_orders (tenant_id, assigned_to);

CREATE TABLE work_order_status_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    work_order_id   UUID NOT NULL,
    from_status     VARCHAR(30),
    to_status       VARCHAR(30) NOT NULL,
    changed_by      UUID NOT NULL,
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    notes           TEXT,
    CONSTRAINT fk_work_order_history_order FOREIGN KEY (tenant_id, work_order_id)
        REFERENCES work_orders (tenant_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_work_order_history_order ON work_order_status_history (tenant_id, work_order_id, changed_at);

ALTER TABLE maintenance_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE maintenance_requests FORCE ROW LEVEL SECURITY;
CREATE POLICY maintenance_requests_tenant_isolation ON maintenance_requests
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE work_orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_orders FORCE ROW LEVEL SECURITY;
CREATE POLICY work_orders_tenant_isolation ON work_orders
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE work_order_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_status_history FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_status_history_tenant_isolation ON work_order_status_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);