-- Phase 10: stock movements and balances (FR-INV-002 / FR-INV-003 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.movement.read', 'inventory', 'read', 'View stock movements and balances'),
    ('inventory.movement.manage', 'inventory', 'manage', 'Record stock receipts, issues, transfers and adjustments');

CREATE TABLE stock_balances (
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    inventory_item_id    UUID NOT NULL,
    stock_location_id    UUID NOT NULL,
    quantity_on_hand     NUMERIC(20, 4) NOT NULL DEFAULT 0,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    PRIMARY KEY (tenant_id, inventory_item_id, stock_location_id),
    CONSTRAINT fk_stock_balances_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_stock_balances_location FOREIGN KEY (tenant_id, stock_location_id)
        REFERENCES stock_locations (tenant_id, id),
    CONSTRAINT chk_stock_balances_qty CHECK (quantity_on_hand >= 0)
);

CREATE TABLE stock_movements (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    inventory_item_id    UUID NOT NULL,
    stock_location_id    UUID NOT NULL,
    movement_type        VARCHAR(50) NOT NULL,
    quantity             NUMERIC(20, 4) NOT NULL,
    reference_number     VARCHAR(150),
    performed_by         UUID NOT NULL,
    related_movement_id  UUID REFERENCES stock_movements (id),
    notes                TEXT,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stock_movements_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_stock_movements_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_stock_movements_location FOREIGN KEY (tenant_id, stock_location_id)
        REFERENCES stock_locations (tenant_id, id),
    CONSTRAINT chk_stock_movements_type CHECK (
        movement_type IN ('RECEIPT', 'ISSUE', 'TRANSFER_OUT', 'TRANSFER_IN', 'ADJUSTMENT')
    ),
    CONSTRAINT chk_stock_movements_quantity CHECK (quantity > 0)
);

CREATE INDEX idx_stock_movements_tenant_created ON stock_movements (tenant_id, created_at DESC);
CREATE INDEX idx_stock_movements_tenant_item ON stock_movements (tenant_id, inventory_item_id);
CREATE INDEX idx_stock_movements_tenant_location ON stock_movements (tenant_id, stock_location_id);
CREATE INDEX idx_stock_balances_tenant_location ON stock_balances (tenant_id, stock_location_id);

ALTER TABLE stock_balances ENABLE ROW LEVEL SECURITY;
ALTER TABLE stock_balances FORCE ROW LEVEL SECURITY;

CREATE POLICY stock_balances_tenant_isolation ON stock_balances
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE stock_movements ENABLE ROW LEVEL SECURITY;
ALTER TABLE stock_movements FORCE ROW LEVEL SECURITY;

CREATE POLICY stock_movements_tenant_isolation ON stock_movements
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);