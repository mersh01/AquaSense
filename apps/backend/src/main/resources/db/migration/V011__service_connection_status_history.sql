-- FR-CUS-005: service connection status change history

CREATE TABLE service_connection_status_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    connection_id   UUID NOT NULL,
    from_status     VARCHAR(30),
    to_status       VARCHAR(30) NOT NULL,
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    changed_by_user_id UUID,
    notes           TEXT,
    CONSTRAINT fk_conn_status_history_connection
        FOREIGN KEY (tenant_id, connection_id)
        REFERENCES service_connections (tenant_id, id)
);

CREATE INDEX idx_conn_status_history_connection
    ON service_connection_status_history (tenant_id, connection_id, changed_at DESC);

ALTER TABLE service_connection_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_connection_status_history FORCE ROW LEVEL SECURITY;

CREATE POLICY service_connection_status_history_isolation ON service_connection_status_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);