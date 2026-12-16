-- Phase 7: Meter reading lifecycle statuses & corrections (FR-MET-001, FR-MET-005)

INSERT INTO permissions (code, module, action, description) VALUES
    ('telemetry.correct', 'telemetry', 'correct', 'Correct meter readings with audit provenance');

ALTER TABLE meter_readings
    DROP CONSTRAINT chk_meter_readings_validation;

ALTER TABLE meter_readings
    ADD CONSTRAINT chk_meter_readings_validation CHECK (
        validation_status IN ('RAW', 'PENDING', 'ACCEPTED', 'VALIDATED', 'REJECTED', 'QUARANTINED', 'CORRECTED')
    );

ALTER TABLE meter_readings
    ADD COLUMN calculation_version VARCHAR(50) NOT NULL DEFAULT 'v1';

CREATE TABLE meter_reading_corrections (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    meter_reading_id    UUID NOT NULL REFERENCES meter_readings (id) ON DELETE CASCADE,
    original_value      NUMERIC(20, 6) NOT NULL,
    corrected_value     NUMERIC(20, 6) NOT NULL,
    original_unit       VARCHAR(20) NOT NULL,
    corrected_unit      VARCHAR(20) NOT NULL,
    reason              TEXT NOT NULL,
    actor_user_id       UUID NOT NULL,
    calculation_version VARCHAR(50) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_meter_reading_corrections_reading
    ON meter_reading_corrections (tenant_id, meter_reading_id, created_at ASC);

ALTER TABLE meter_reading_corrections ENABLE ROW LEVEL SECURITY;
ALTER TABLE meter_reading_corrections FORCE ROW LEVEL SECURITY;

CREATE POLICY meter_reading_corrections_tenant_isolation ON meter_reading_corrections
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
