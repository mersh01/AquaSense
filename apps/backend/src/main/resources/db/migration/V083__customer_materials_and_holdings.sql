-- Phase 10 increment 4 (foundation): customer material registration after finalized customer work

CREATE TABLE customer_materials (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    customer_id             UUID NOT NULL,
    service_connection_id   UUID NOT NULL,
    inventory_item_id       UUID NOT NULL,
    serial_unit_id          UUID,
    device_id               UUID,
    quantity                NUMERIC(20, 4) NOT NULL,
    work_order_id           UUID NOT NULL,
    stock_movement_id       UUID,
    field_review_id         UUID,
    registration_source     VARCHAR(40) NOT NULL,
    registered_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    registered_by_user_id   UUID NOT NULL REFERENCES users (id),
    CONSTRAINT chk_customer_materials_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_customer_materials_source CHECK (registration_source IN (
        'FIELD_METER_INSTALL', 'WORK_ORDER_PART'
    )),
    CONSTRAINT fk_customer_materials_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_customer_materials_serial FOREIGN KEY (tenant_id, serial_unit_id)
        REFERENCES inventory_serial_units (tenant_id, id)
);

CREATE INDEX idx_customer_materials_tenant_connection
    ON customer_materials (tenant_id, service_connection_id, registered_at DESC);

CREATE INDEX idx_customer_materials_tenant_customer
    ON customer_materials (tenant_id, customer_id, registered_at DESC);

CREATE UNIQUE INDEX uq_customer_materials_stock_movement
    ON customer_materials (tenant_id, stock_movement_id)
    WHERE stock_movement_id IS NOT NULL;

CREATE UNIQUE INDEX uq_customer_materials_field_review
    ON customer_materials (tenant_id, field_review_id)
    WHERE field_review_id IS NOT NULL;

ALTER TABLE customer_materials ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_materials FORCE ROW LEVEL SECURITY;
CREATE POLICY customer_materials_tenant_isolation ON customer_materials
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);