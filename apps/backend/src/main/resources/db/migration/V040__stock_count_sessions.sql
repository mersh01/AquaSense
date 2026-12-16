-- Phase 10: stock counts and variance approval (FR-INV-005 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('inventory.stockcount.read', 'inventory', 'read', 'View stock count sessions'),
    ('inventory.stockcount.manage', 'inventory', 'manage', 'Create and submit stock counts'),
    ('inventory.stockcount.approve', 'inventory', 'approve', 'Approve stock count variances');

CREATE TABLE stock_count_sessions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id),
    stock_location_id UUID NOT NULL,
    status            VARCHAR(30) NOT NULL,
    created_by        UUID NOT NULL,
    submitted_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stock_count_sessions_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_stock_count_sessions_status CHECK (
        status IN ('OPEN', 'SUBMITTED', 'CLOSED', 'CANCELLED')
    )
);

CREATE INDEX idx_stock_count_sessions_tenant_location ON stock_count_sessions (tenant_id, stock_location_id);
CREATE INDEX idx_stock_count_sessions_tenant_status ON stock_count_sessions (tenant_id, status);

CREATE TABLE stock_count_lines (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    session_id              UUID NOT NULL,
    inventory_item_id       UUID NOT NULL,
    system_quantity_on_hand NUMERIC(18, 3) NOT NULL DEFAULT 0,
    counted_quantity        NUMERIC(18, 3) NOT NULL,
    variance_quantity       NUMERIC(18, 3) NOT NULL,
    line_status             VARCHAR(30) NOT NULL,
    adjustment_movement_id  UUID,
    approved_by             UUID,
    approved_at             TIMESTAMPTZ,
    rejection_reason        TEXT,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stock_count_lines_session_item UNIQUE (tenant_id, session_id, inventory_item_id),
    CONSTRAINT fk_stock_count_lines_session FOREIGN KEY (tenant_id, session_id)
        REFERENCES stock_count_sessions (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_stock_count_lines_status CHECK (
        line_status IN ('PENDING', 'APPROVED', 'REJECTED', 'NO_VARIANCE')
    )
);

CREATE INDEX idx_stock_count_lines_session ON stock_count_lines (tenant_id, session_id);

ALTER TABLE stock_count_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE stock_count_sessions FORCE ROW LEVEL SECURITY;
CREATE POLICY stock_count_sessions_tenant_isolation ON stock_count_sessions
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE stock_count_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE stock_count_lines FORCE ROW LEVEL SECURITY;
CREATE POLICY stock_count_lines_tenant_isolation ON stock_count_lines
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);