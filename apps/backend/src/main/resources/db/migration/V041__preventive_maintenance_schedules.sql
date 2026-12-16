-- FR-MNT-005 partial: preventive maintenance schedules and due/overdue reporting

INSERT INTO permissions (code, module, action, description) VALUES
    ('maintenance.schedule.read', 'maintenance', 'read', 'View preventive maintenance schedules and due reports'),
    ('maintenance.schedule.manage', 'maintenance', 'manage', 'Create and manage preventive maintenance schedules');

CREATE TABLE preventive_maintenance_schedules (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    organization_unit_id    UUID NOT NULL,
    device_id               UUID,
    service_connection_id   UUID,
    title                   VARCHAR(200) NOT NULL,
    description             TEXT,
    interval_days           INT NOT NULL,
    next_due_at             TIMESTAMPTZ NOT NULL,
    last_completed_at       TIMESTAMPTZ,
    open_work_order_id      UUID,
    status                  VARCHAR(30) NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_preventive_schedules_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_preventive_schedules_interval CHECK (interval_days > 0),
    CONSTRAINT chk_preventive_schedules_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_preventive_schedules_target CHECK (
        device_id IS NOT NULL OR service_connection_id IS NOT NULL
    ),
    CONSTRAINT fk_preventive_schedules_open_wo FOREIGN KEY (tenant_id, open_work_order_id)
        REFERENCES work_orders (tenant_id, id)
);

CREATE INDEX idx_preventive_schedules_tenant_due
    ON preventive_maintenance_schedules (tenant_id, status, next_due_at);
CREATE INDEX idx_preventive_schedules_tenant_open_wo
    ON preventive_maintenance_schedules (tenant_id, open_work_order_id);

ALTER TABLE preventive_maintenance_schedules ENABLE ROW LEVEL SECURITY;
ALTER TABLE preventive_maintenance_schedules FORCE ROW LEVEL SECURITY;
CREATE POLICY preventive_schedules_tenant_isolation ON preventive_maintenance_schedules
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);