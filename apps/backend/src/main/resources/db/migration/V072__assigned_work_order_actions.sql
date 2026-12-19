-- Field participation is opt-in: no grants to existing roles or tenant templates.
INSERT INTO permissions (code, module, action, description) VALUES
    ('maintenance.workorder.field', 'maintenance', 'field', 'Participate in assigned field work orders');

ALTER TABLE work_orders ADD COLUMN accepted_at TIMESTAMPTZ;

CREATE TABLE work_order_field_actions (
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    user_id         UUID NOT NULL REFERENCES users (id),
    operation_id    UUID NOT NULL,
    work_order_id   UUID NOT NULL,
    action          VARCHAR(16) NOT NULL CHECK (action IN ('ACCEPT', 'START', 'NOTE', 'COMPLETE')),
    request_hash    VARCHAR(64) NOT NULL,
    result          JSONB NOT NULL,
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (tenant_id, user_id, operation_id),
    FOREIGN KEY (tenant_id, work_order_id) REFERENCES work_orders (tenant_id, id)
);

CREATE INDEX idx_work_order_field_actions_order
    ON work_order_field_actions (tenant_id, work_order_id, recorded_at);

ALTER TABLE work_order_field_actions ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_field_actions FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_field_actions_tenant_isolation ON work_order_field_actions
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
