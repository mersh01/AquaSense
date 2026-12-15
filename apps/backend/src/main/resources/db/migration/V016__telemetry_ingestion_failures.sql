-- FR-IOT-002: record rejected telemetry without treating as valid readings

CREATE TABLE telemetry_ingestion_failures (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    device_id           UUID,
    external_device_id  VARCHAR(150) NOT NULL,
    message_id          VARCHAR(150),
    failure_code        VARCHAR(50) NOT NULL,
    failure_detail      VARCHAR(500) NOT NULL,
    received_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_telemetry_failures_device
        FOREIGN KEY (tenant_id, device_id)
        REFERENCES devices (tenant_id, id)
);

CREATE INDEX idx_telemetry_failures_tenant_received
    ON telemetry_ingestion_failures (tenant_id, received_at DESC);

ALTER TABLE telemetry_ingestion_failures ENABLE ROW LEVEL SECURITY;
ALTER TABLE telemetry_ingestion_failures FORCE ROW LEVEL SECURITY;

CREATE POLICY telemetry_ingestion_failures_isolation ON telemetry_ingestion_failures
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);