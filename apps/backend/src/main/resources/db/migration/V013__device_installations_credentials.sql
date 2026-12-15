-- FR-DEV-003 device installations, FR-DEV-002 credential references

INSERT INTO permissions (code, module, action, description) VALUES
    ('device.install', 'device', 'install', 'Install and remove devices on service connections'),
    ('device.credential.provision', 'device', 'credential_provision', 'Provision device credential references');

CREATE TABLE device_installations (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    device_id               UUID NOT NULL,
    service_connection_id   UUID NOT NULL,
    installed_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    removed_at              TIMESTAMPTZ,
    installation_status     VARCHAR(30) NOT NULL,
    installed_by            UUID,
    notes                   TEXT,
    CONSTRAINT fk_device_installations_device
        FOREIGN KEY (tenant_id, device_id)
        REFERENCES devices (tenant_id, id),
    CONSTRAINT fk_device_installations_connection
        FOREIGN KEY (tenant_id, service_connection_id)
        REFERENCES service_connections (tenant_id, id),
    CONSTRAINT chk_device_installations_status CHECK (
        installation_status IN ('ACTIVE', 'REMOVED')
    )
);

CREATE UNIQUE INDEX uq_device_installations_active_device
    ON device_installations (tenant_id, device_id)
    WHERE removed_at IS NULL AND installation_status = 'ACTIVE';

CREATE UNIQUE INDEX uq_device_installations_active_connection
    ON device_installations (tenant_id, service_connection_id)
    WHERE removed_at IS NULL AND installation_status = 'ACTIVE';

CREATE INDEX idx_device_installations_device ON device_installations (tenant_id, device_id);
CREATE INDEX idx_device_installations_connection ON device_installations (tenant_id, service_connection_id);

ALTER TABLE device_installations ENABLE ROW LEVEL SECURITY;
ALTER TABLE device_installations FORCE ROW LEVEL SECURITY;

CREATE POLICY device_installations_tenant_isolation ON device_installations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE device_credentials (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id        UUID NOT NULL REFERENCES tenants (id),
    device_id        UUID NOT NULL,
    credential_type  VARCHAR(50) NOT NULL,
    secret_reference VARCHAR(255) NOT NULL,
    created_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at       TIMESTAMPTZ,
    revoked_at       TIMESTAMPTZ,
    CONSTRAINT fk_device_credentials_device
        FOREIGN KEY (tenant_id, device_id)
        REFERENCES devices (tenant_id, id),
    CONSTRAINT chk_device_credentials_type CHECK (
        credential_type IN ('MQTT_PASSWORD', 'MQTT_CERTIFICATE', 'API_KEY')
    )
);

CREATE INDEX idx_device_credentials_device ON device_credentials (tenant_id, device_id);

ALTER TABLE device_credentials ENABLE ROW LEVEL SECURITY;
ALTER TABLE device_credentials FORCE ROW LEVEL SECURITY;

CREATE POLICY device_credentials_tenant_isolation ON device_credentials
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);