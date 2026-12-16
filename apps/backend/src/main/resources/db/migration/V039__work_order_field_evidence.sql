-- Phase 14: work order field evidence (FR-MNT-004 partial)

CREATE TABLE work_order_field_evidence (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    work_order_id           UUID NOT NULL,
    inspection_notes        TEXT,
    installation_details    TEXT,
    recorded_by             UUID NOT NULL,
    recorded_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_work_order_field_evidence_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT fk_work_order_field_evidence_order FOREIGN KEY (tenant_id, work_order_id)
        REFERENCES work_orders (tenant_id, id)
);

CREATE INDEX idx_work_order_field_evidence_order ON work_order_field_evidence (tenant_id, work_order_id, recorded_at DESC);

CREATE TABLE work_order_evidence_photos (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    evidence_id     UUID NOT NULL,
    storage_uri     VARCHAR(2000) NOT NULL,
    caption         VARCHAR(500),
    CONSTRAINT fk_work_order_evidence_photos_evidence FOREIGN KEY (tenant_id, evidence_id)
        REFERENCES work_order_field_evidence (tenant_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_work_order_evidence_photos_evidence ON work_order_evidence_photos (tenant_id, evidence_id);

CREATE TABLE work_order_parts_used (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    work_order_id       UUID NOT NULL,
    evidence_id         UUID NOT NULL,
    inventory_item_id   UUID NOT NULL,
    stock_location_id   UUID NOT NULL,
    quantity            NUMERIC(18, 3) NOT NULL CHECK (quantity > 0),
    stock_movement_id   UUID,
    notes               TEXT,
    CONSTRAINT fk_work_order_parts_used_order FOREIGN KEY (tenant_id, work_order_id)
        REFERENCES work_orders (tenant_id, id),
    CONSTRAINT fk_work_order_parts_used_evidence FOREIGN KEY (tenant_id, evidence_id)
        REFERENCES work_order_field_evidence (tenant_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_work_order_parts_used_order ON work_order_parts_used (tenant_id, work_order_id);

ALTER TABLE work_order_field_evidence ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_field_evidence FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_field_evidence_tenant_isolation ON work_order_field_evidence
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE work_order_evidence_photos ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_evidence_photos FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_evidence_photos_tenant_isolation ON work_order_evidence_photos
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE work_order_parts_used ENABLE ROW LEVEL SECURITY;
ALTER TABLE work_order_parts_used FORCE ROW LEVEL SECURITY;
CREATE POLICY work_order_parts_used_tenant_isolation ON work_order_parts_used
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);