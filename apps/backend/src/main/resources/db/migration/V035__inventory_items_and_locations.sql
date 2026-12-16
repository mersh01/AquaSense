-- Phase 10: inventory catalog and stock locations (FR-INV-001 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.item.read', 'inventory', 'read', 'View inventory items'),
    ('inventory.item.manage', 'inventory', 'manage', 'Create and update inventory items'),
    ('inventory.location.read', 'inventory', 'read', 'View stock locations'),
    ('inventory.location.manage', 'inventory', 'manage', 'Create and update stock locations');

CREATE TABLE inventory_items (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id),
    item_code         VARCHAR(100) NOT NULL,
    name              VARCHAR(200) NOT NULL,
    category          VARCHAR(100) NOT NULL,
    unit_of_measure   VARCHAR(30) NOT NULL,
    tracks_serial     BOOLEAN NOT NULL DEFAULT FALSE,
    minimum_stock     NUMERIC(20, 4),
    status            VARCHAR(30) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_inventory_items_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_inventory_items_tenant_code UNIQUE (tenant_id, item_code),
    CONSTRAINT chk_inventory_items_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_inventory_items_tenant_name ON inventory_items (tenant_id, name);
CREATE INDEX idx_inventory_items_tenant_category ON inventory_items (tenant_id, category);

CREATE TABLE stock_locations (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    organization_unit_id UUID NOT NULL,
    name                 VARCHAR(150) NOT NULL,
    code                 VARCHAR(100) NOT NULL,
    status               VARCHAR(30) NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stock_locations_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_stock_locations_tenant_code UNIQUE (tenant_id, code),
    CONSTRAINT chk_stock_locations_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_stock_locations_tenant_org ON stock_locations (tenant_id, organization_unit_id);

ALTER TABLE inventory_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE inventory_items FORCE ROW LEVEL SECURITY;

CREATE POLICY inventory_items_tenant_isolation ON inventory_items
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE stock_locations ENABLE ROW LEVEL SECURITY;
ALTER TABLE stock_locations FORCE ROW LEVEL SECURITY;

CREATE POLICY stock_locations_tenant_isolation ON stock_locations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);