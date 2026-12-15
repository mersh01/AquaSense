-- Phase 6 foundation: validated meter readings (ingestion API; MQTT bridge deferred)

INSERT INTO permissions (code, module, action, description) VALUES
    ('telemetry.read', 'telemetry', 'read', 'View telemetry readings'),
    ('telemetry.ingest', 'telemetry', 'ingest', 'Ingest validated device readings');

CREATE TABLE meter_readings (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id),
    device_id         UUID NOT NULL,
    installation_id   UUID,
    message_id        VARCHAR(150) NOT NULL,
    sequence_number   BIGINT,
    reading_value     NUMERIC(20, 6) NOT NULL,
    reading_unit      VARCHAR(20) NOT NULL,
    measured_at       TIMESTAMPTZ NOT NULL,
    received_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    validation_status VARCHAR(30) NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_meter_readings_device
        FOREIGN KEY (tenant_id, device_id)
        REFERENCES devices (tenant_id, id),
    CONSTRAINT uq_meter_readings_message
        UNIQUE (tenant_id, device_id, message_id),
    CONSTRAINT chk_meter_readings_validation CHECK (
        validation_status IN ('ACCEPTED', 'REJECTED', 'QUARANTINED')
    )
);

CREATE INDEX idx_meter_readings_device_measured
    ON meter_readings (tenant_id, device_id, measured_at DESC);

ALTER TABLE meter_readings ENABLE ROW LEVEL SECURITY;
ALTER TABLE meter_readings FORCE ROW LEVEL SECURITY;

CREATE POLICY meter_readings_tenant_isolation ON meter_readings
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);