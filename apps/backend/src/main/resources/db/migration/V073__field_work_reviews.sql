-- Every attempt is retained. A rejected record is never overwritten by a resubmission.
CREATE TABLE field_work_reviews (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    work_order_id UUID NOT NULL,
    work_revision TIMESTAMPTZ NOT NULL,
    service_connection_id UUID NOT NULL,
    organization_unit_id UUID NOT NULL,
    customer_id UUID NOT NULL,
    technician_id UUID NOT NULL REFERENCES users(id),
    operation_id UUID NOT NULL,
    request_hash VARCHAR(64) NOT NULL,
    issue_type VARCHAR(100) NOT NULL,
    status VARCHAR(25) NOT NULL CHECK (status IN
        ('PENDING_REVIEW', 'APPROVED', 'REJECTED', 'PROCESSED', 'SUBMITTED')),
    unit_id UUID,
    device_id UUID,
    previous_device_id UUID,
    serial_number TEXT,
    model TEXT,
    reading NUMERIC CHECK (reading >= 0),
    old_reading NUMERIC CHECK (old_reading >= 0),
    replacement_reason TEXT,
    notes TEXT NOT NULL,
    latitude NUMERIC NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude NUMERIC NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    accuracy_meters NUMERIC CHECK (accuracy_meters >= 0),
    photo_ids UUID[] NOT NULL CHECK (cardinality(photo_ids) BETWEEN 1 AND 8),
    measured_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL,
    decided_at TIMESTAMPTZ,
    decided_by UUID REFERENCES users(id),
    reason TEXT,
    processed_at TIMESTAMPTZ,
    processed_by UUID REFERENCES users(id),
    reading_status TEXT,
    UNIQUE (tenant_id, technician_id, operation_id),
    FOREIGN KEY (tenant_id, work_order_id) REFERENCES work_orders(tenant_id, id),
    FOREIGN KEY (tenant_id, service_connection_id) REFERENCES service_connections(tenant_id, id),
    FOREIGN KEY (tenant_id, customer_id) REFERENCES customers(tenant_id, id),
    FOREIGN KEY (tenant_id, unit_id) REFERENCES inventory_serial_units(tenant_id, id),
    FOREIGN KEY (tenant_id, device_id) REFERENCES devices(tenant_id, id),
    FOREIGN KEY (tenant_id, previous_device_id) REFERENCES devices(tenant_id, id),
    CHECK (status <> 'REJECTED' OR (reason IS NOT NULL AND length(trim(reason)) > 0)),
    CHECK (status NOT IN ('APPROVED','REJECTED','PROCESSED') OR
        (decided_at IS NOT NULL AND decided_by IS NOT NULL AND decided_by <> technician_id)),
    CHECK (status <> 'PROCESSED' OR (processed_at IS NOT NULL AND processed_by IS NOT NULL))
);

CREATE UNIQUE INDEX uq_field_review_current ON field_work_reviews(tenant_id, work_order_id)
    WHERE status <> 'REJECTED';
CREATE INDEX ix_field_review_order ON field_work_reviews(tenant_id, work_order_id, submitted_at DESC);
CREATE INDEX ix_field_review_customer ON field_work_reviews(tenant_id, customer_id, submitted_at DESC);
ALTER TABLE field_work_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE field_work_reviews FORCE ROW LEVEL SECURITY;
CREATE POLICY field_work_reviews_tenant ON field_work_reviews
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
