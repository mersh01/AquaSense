-- Custody-to-custody transfers. The holder requests material for themselves;
-- moving held stock to another person requires that person's acceptance.

CREATE TABLE material_custody_transfers (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id             UUID NOT NULL REFERENCES tenants (id),
    from_user_id          UUID NOT NULL REFERENCES users (id),
    to_user_id            UUID NOT NULL REFERENCES users (id),
    organization_unit_id  UUID NOT NULL,
    status                VARCHAR(30) NOT NULL,
    notes                 VARCHAR(2000),
    rejection_reason      VARCHAR(2000),
    submitted_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at            TIMESTAMPTZ,
    decided_by_user_id    UUID REFERENCES users (id),
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_material_custody_transfers_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_material_custody_transfers_parties CHECK (from_user_id <> to_user_id),
    CONSTRAINT chk_material_custody_transfers_status CHECK (status IN (
        'PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED'
    ))
);

CREATE INDEX idx_material_custody_transfers_from ON material_custody_transfers (tenant_id, from_user_id, status);
CREATE INDEX idx_material_custody_transfers_to ON material_custody_transfers (tenant_id, to_user_id, status);

CREATE TABLE material_custody_transfer_lines (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    transfer_id         UUID NOT NULL,
    inventory_item_id   UUID NOT NULL,
    serial_unit_id      UUID,
    quantity            NUMERIC(20, 4) NOT NULL,
    CONSTRAINT uq_material_custody_transfer_lines_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_material_custody_transfer_lines_transfer FOREIGN KEY (tenant_id, transfer_id)
        REFERENCES material_custody_transfers (tenant_id, id),
    CONSTRAINT fk_material_custody_transfer_lines_item FOREIGN KEY (tenant_id, inventory_item_id)
        REFERENCES inventory_items (tenant_id, id),
    CONSTRAINT fk_material_custody_transfer_lines_serial FOREIGN KEY (tenant_id, serial_unit_id)
        REFERENCES inventory_serial_units (tenant_id, id),
    CONSTRAINT chk_material_custody_transfer_lines_qty CHECK (quantity > 0)
);

CREATE INDEX idx_material_custody_transfer_lines_transfer
    ON material_custody_transfer_lines (tenant_id, transfer_id);

ALTER TABLE material_custody_transfers ENABLE ROW LEVEL SECURITY;
ALTER TABLE material_custody_transfers FORCE ROW LEVEL SECURITY;
CREATE POLICY material_custody_transfers_tenant_isolation ON material_custody_transfers
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE material_custody_transfer_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE material_custody_transfer_lines FORCE ROW LEVEL SECURITY;
CREATE POLICY material_custody_transfer_lines_tenant_isolation ON material_custody_transfer_lines
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
