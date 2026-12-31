-- Phase 10 extension: material requests, custody locations, reservations (phase 1)

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.material.request', 'inventory', 'request', 'Create material requests'),
    ('inventory.material.approve', 'inventory', 'approve', 'Approve or reject material requests'),
    ('inventory.material.read', 'inventory', 'read', 'View material requests and custody holdings');

ALTER TABLE stock_locations
    ADD COLUMN location_type VARCHAR(30) NOT NULL DEFAULT 'WAREHOUSE',
    ADD COLUMN holder_user_id UUID REFERENCES users (id),
    ADD CONSTRAINT chk_stock_locations_type CHECK (location_type IN ('WAREHOUSE', 'CUSTODY')),
    ADD CONSTRAINT chk_stock_locations_custody_holder CHECK (
        (location_type = 'CUSTODY' AND holder_user_id IS NOT NULL)
        OR (location_type = 'WAREHOUSE' AND holder_user_id IS NULL)
    );

CREATE UNIQUE INDEX uq_stock_locations_tenant_custody_holder
    ON stock_locations (tenant_id, holder_user_id)
    WHERE location_type = 'CUSTODY';

ALTER TABLE stock_balances
    ADD COLUMN quantity_reserved NUMERIC(20, 4) NOT NULL DEFAULT 0,
    ADD CONSTRAINT chk_stock_balances_reserved_non_negative CHECK (quantity_reserved >= 0),
    ADD CONSTRAINT chk_stock_balances_reserved_lte_on_hand CHECK (quantity_reserved <= quantity_on_hand);

ALTER TABLE stock_movements
    ADD COLUMN material_request_id UUID,
    ADD COLUMN recipient_user_id UUID REFERENCES users (id);

CREATE TABLE material_requests (
    id                       UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                UUID NOT NULL REFERENCES tenants (id),
    requester_user_id        UUID NOT NULL REFERENCES users (id),
    recipient_user_id        UUID NOT NULL REFERENCES users (id),
    source_stock_location_id UUID NOT NULL,
    organization_unit_id     UUID NOT NULL,
    purpose                  VARCHAR(50) NOT NULL,
    work_order_id            UUID,
    status                   VARCHAR(40) NOT NULL,
    rejection_reason         VARCHAR(2000),
    idempotency_key          VARCHAR(150),
    submitted_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at               TIMESTAMPTZ,
    decided_by_user_id       UUID REFERENCES users (id),
    created_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at               TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_material_requests_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_material_requests_idempotency UNIQUE (tenant_id, idempotency_key),
    CONSTRAINT fk_material_requests_source_location FOREIGN KEY (tenant_id, source_stock_location_id)
        REFERENCES stock_locations (tenant_id, id),
    CONSTRAINT chk_material_requests_purpose CHECK (purpose IN (
        'CUSTOMER_WORK_ORDER', 'NETWORK_PLANT', 'INTERNAL', 'STANDING_STOCK'
    )),
    CONSTRAINT chk_material_requests_status CHECK (status IN (
        'SUBMITTED', 'APPROVED', 'REJECTED', 'CANCELLED'
    ))
);

CREATE INDEX idx_material_requests_tenant_status ON material_requests (tenant_id, status);
CREATE INDEX idx_material_requests_recipient ON material_requests (tenant_id, recipient_user_id);

CREATE TABLE material_request_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    material_request_id UUID NOT NULL,
    inventory_item_id   UUID NOT NULL,
    serial_unit_id      UUID,
    requested_quantity  NUMERIC(20, 4) NOT NULL,
    approved_quantity   NUMERIC(20, 4),
    CONSTRAINT uq_material_request_lines_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_material_request_lines_request FOREIGN KEY (tenant_id, material_request_id)
        REFERENCES material_requests (tenant_id, id),
    CONSTRAINT fk_material_request_lines_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_material_request_lines_serial FOREIGN KEY (tenant_id, serial_unit_id)
        REFERENCES inventory_serial_units (tenant_id, id),
    CONSTRAINT chk_material_request_lines_requested_positive CHECK (requested_quantity > 0),
    CONSTRAINT chk_material_request_lines_approved_non_negative CHECK (
        approved_quantity IS NULL OR approved_quantity >= 0
    )
);

CREATE INDEX idx_material_request_lines_request ON material_request_lines (tenant_id, material_request_id);

CREATE TABLE material_events (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    event_type          VARCHAR(80) NOT NULL,
    actor_user_id       UUID NOT NULL REFERENCES users (id),
    material_request_id UUID,
    inventory_item_id   UUID,
    serial_unit_id      UUID,
    stock_location_id   UUID,
    quantity            NUMERIC(20, 4),
    details             JSONB NOT NULL DEFAULT '{}',
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_material_events_request FOREIGN KEY (tenant_id, material_request_id)
        REFERENCES material_requests (tenant_id, id)
);

CREATE INDEX idx_material_events_tenant_request ON material_events (tenant_id, material_request_id);
CREATE INDEX idx_material_events_tenant_created ON material_events (tenant_id, created_at DESC);

ALTER TABLE material_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE material_requests FORCE ROW LEVEL SECURITY;
CREATE POLICY material_requests_tenant_isolation ON material_requests
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE material_request_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE material_request_lines FORCE ROW LEVEL SECURITY;
CREATE POLICY material_request_lines_tenant_isolation ON material_request_lines
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE material_events ENABLE ROW LEVEL SECURITY;
ALTER TABLE material_events FORCE ROW LEVEL SECURITY;
CREATE POLICY material_events_tenant_isolation ON material_events
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE stock_movements
    ADD CONSTRAINT fk_stock_movements_material_request FOREIGN KEY (tenant_id, material_request_id)
        REFERENCES material_requests (tenant_id, id);

ALTER TABLE inventory_serial_units DROP CONSTRAINT chk_inventory_serial_units_status;
ALTER TABLE inventory_serial_units ADD CONSTRAINT chk_inventory_serial_units_status CHECK (
    status IN ('IN_STOCK', 'RESERVED', 'INSTALLED', 'RETIRED')
);