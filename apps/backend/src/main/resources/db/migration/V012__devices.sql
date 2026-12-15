-- Phase 5 foundation: device models catalog and tenant device registry (FR-DEV-001)

INSERT INTO permissions (code, module, action, description) VALUES
    ('device.read', 'device', 'read', 'View devices and models'),
    ('device.create', 'device', 'create', 'Register devices'),
    ('device.update', 'device', 'update', 'Update device registry records');

CREATE TABLE device_models (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    manufacturer     VARCHAR(150) NOT NULL,
    model_name       VARCHAR(150) NOT NULL,
    hardware_version VARCHAR(100),
    protocol         VARCHAR(50) NOT NULL,
    capabilities     JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_device_models_identity UNIQUE (manufacturer, model_name, hardware_version)
);

-- Reference model for development and integration tests
INSERT INTO device_models (id, manufacturer, model_name, hardware_version, protocol, capabilities)
VALUES (
    'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',
    'AquaSense',
    'AS-WM-100',
    '1.0',
    'MQTT',
    '{"telemetry":["volume","flow"],"commands":["valve_close"]}'::jsonb
);

CREATE TABLE devices (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          UUID NOT NULL REFERENCES tenants (id),
    device_model_id    UUID NOT NULL REFERENCES device_models (id),
    serial_number      VARCHAR(150) NOT NULL,
    external_device_id VARCHAR(150) NOT NULL,
    status             VARCHAR(30) NOT NULL,
    firmware_version   VARCHAR(100),
    last_seen_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_devices_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_devices_tenant_serial UNIQUE (tenant_id, serial_number),
    CONSTRAINT uq_devices_tenant_external UNIQUE (tenant_id, external_device_id),
    CONSTRAINT chk_devices_status CHECK (
        status IN ('REGISTERED', 'PROVISIONED', 'ACTIVE', 'INACTIVE', 'DECOMMISSIONED')
    )
);

CREATE INDEX idx_devices_tenant_status ON devices (tenant_id, status);

ALTER TABLE devices ENABLE ROW LEVEL SECURITY;
ALTER TABLE devices FORCE ROW LEVEL SECURITY;

CREATE POLICY devices_tenant_isolation ON devices
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);