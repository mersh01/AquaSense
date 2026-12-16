-- Phase 10: serialized inventory units linked to devices (FR-INV-004 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.serial.read', 'inventory', 'read', 'View serialized inventory units'),
    ('inventory.serial.manage', 'inventory', 'manage', 'Receive and link serialized inventory units');

CREATE TABLE inventory_serial_units (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id),
    inventory_item_id UUID NOT NULL,
    serial_number     VARCHAR(150) NOT NULL,
    stock_location_id UUID,
    status            VARCHAR(30) NOT NULL,
    device_id         UUID,
    linked_at         TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_inventory_serial_units_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_inventory_serial_units_tenant_serial UNIQUE (tenant_id, serial_number),
    CONSTRAINT fk_inventory_serial_units_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_inventory_serial_units_location FOREIGN KEY (tenant_id, stock_location_id)
        REFERENCES stock_locations (tenant_id, id),
    CONSTRAINT chk_inventory_serial_units_status CHECK (
        status IN ('IN_STOCK', 'INSTALLED', 'RETIRED')
    )
);

CREATE INDEX idx_inventory_serial_units_tenant_item ON inventory_serial_units (tenant_id, inventory_item_id);
CREATE INDEX idx_inventory_serial_units_tenant_device ON inventory_serial_units (tenant_id, device_id)
    WHERE device_id IS NOT NULL;

ALTER TABLE inventory_serial_units ENABLE ROW LEVEL SECURITY;
ALTER TABLE inventory_serial_units FORCE ROW LEVEL SECURITY;

CREATE POLICY inventory_serial_units_tenant_isolation ON inventory_serial_units
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);