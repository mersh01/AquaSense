-- FR-ORG-005 partial: effective-dated organization and service-area assignments for service connections.

ALTER TABLE service_connections
    ADD COLUMN service_boundary_id UUID;

ALTER TABLE service_connections
    ADD CONSTRAINT fk_service_connections_service_boundary
        FOREIGN KEY (tenant_id, service_boundary_id)
        REFERENCES service_boundaries (tenant_id, id);

CREATE TABLE service_connection_organization_assignment_history (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    connection_id           UUID NOT NULL,
    organization_unit_id    UUID NOT NULL,
    effective_from          TIMESTAMPTZ NOT NULL,
    effective_until         TIMESTAMPTZ,
    assignment_reason       TEXT,
    assigned_by_user_id     UUID,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_sc_org_assign_connection FOREIGN KEY (tenant_id, connection_id)
        REFERENCES service_connections (tenant_id, id),
    CONSTRAINT fk_sc_org_assign_org_unit FOREIGN KEY (tenant_id, organization_unit_id)
        REFERENCES organization_units (tenant_id, id),
    CONSTRAINT chk_sc_org_assign_dates CHECK (
        effective_until IS NULL OR effective_until > effective_from
    )
);

CREATE INDEX idx_sc_org_assign_connection
    ON service_connection_organization_assignment_history (tenant_id, connection_id, effective_from);

CREATE UNIQUE INDEX uq_sc_org_assign_open
    ON service_connection_organization_assignment_history (tenant_id, connection_id)
    WHERE effective_until IS NULL;

ALTER TABLE service_connection_organization_assignment_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_connection_organization_assignment_history FORCE ROW LEVEL SECURITY;

CREATE POLICY sc_org_assign_history_isolation ON service_connection_organization_assignment_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE service_connection_service_area_assignment_history (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    connection_id           UUID NOT NULL,
    service_boundary_id     UUID,
    effective_from          TIMESTAMPTZ NOT NULL,
    effective_until         TIMESTAMPTZ,
    assignment_reason       TEXT,
    assigned_by_user_id     UUID,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_sc_area_assign_connection FOREIGN KEY (tenant_id, connection_id)
        REFERENCES service_connections (tenant_id, id),
    CONSTRAINT fk_sc_area_assign_boundary FOREIGN KEY (tenant_id, service_boundary_id)
        REFERENCES service_boundaries (tenant_id, id),
    CONSTRAINT chk_sc_area_assign_dates CHECK (
        effective_until IS NULL OR effective_until > effective_from
    )
);

CREATE INDEX idx_sc_area_assign_connection
    ON service_connection_service_area_assignment_history (tenant_id, connection_id, effective_from);

CREATE UNIQUE INDEX uq_sc_area_assign_open
    ON service_connection_service_area_assignment_history (tenant_id, connection_id)
    WHERE effective_until IS NULL;

ALTER TABLE service_connection_service_area_assignment_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_connection_service_area_assignment_history FORCE ROW LEVEL SECURITY;

CREATE POLICY sc_area_assign_history_isolation ON service_connection_service_area_assignment_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO service_connection_organization_assignment_history (
    tenant_id, connection_id, organization_unit_id, effective_from)
SELECT tenant_id, id, organization_unit_id, COALESCE(installed_at, created_at)
FROM service_connections;