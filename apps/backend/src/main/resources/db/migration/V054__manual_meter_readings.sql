-- Phase 7: Manual meter readings with evidence, validation and approval (FR-MET-006)

INSERT INTO permissions (code, module, action, description) VALUES
    ('telemetry.manual.submit', 'telemetry', 'manual_submit', 'Submit manual meter readings with evidence'),
    ('telemetry.manual.approve', 'telemetry', 'manual_approve', 'Approve or reject pending manual meter readings');

ALTER TABLE meter_readings
    DROP CONSTRAINT chk_meter_readings_ingestion_channel;

ALTER TABLE meter_readings
    ADD CONSTRAINT chk_meter_readings_ingestion_channel CHECK (
        ingestion_channel IN ('HTTP_API', 'SIMULATOR', 'MQTT', 'MANUAL')
    );

CREATE TABLE manual_meter_reading_submissions (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    device_id            UUID NOT NULL REFERENCES devices (id),
    meter_reading_id     UUID NOT NULL REFERENCES meter_readings (id) ON DELETE CASCADE,
    evidence_storage_uri TEXT NOT NULL,
    evidence_notes       TEXT,
    approval_status      VARCHAR(20) NOT NULL CHECK (approval_status IN ('APPROVED', 'PENDING', 'REJECTED')),
    submitted_by         UUID NOT NULL,
    submitted_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reviewed_by          UUID,
    reviewed_at          TIMESTAMPTZ,
    review_notes         TEXT
);

CREATE INDEX idx_manual_meter_reading_submissions_tenant_status
    ON manual_meter_reading_submissions (tenant_id, approval_status, submitted_at DESC);

CREATE INDEX idx_manual_meter_reading_submissions_device
    ON manual_meter_reading_submissions (tenant_id, device_id, submitted_at DESC);

ALTER TABLE manual_meter_reading_submissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE manual_meter_reading_submissions FORCE ROW LEVEL SECURITY;

CREATE POLICY manual_meter_reading_submissions_tenant_isolation ON manual_meter_reading_submissions
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
