-- Phase 4: customer accounts (FR-CUS-002) and service connections (FR-CUS-003)

INSERT INTO permissions (code, module, action, description) VALUES
    ('connection.read', 'connection', 'read', 'View service connections'),
    ('connection.create', 'connection', 'create', 'Register service connections'),
    ('connection.update', 'connection', 'update', 'Update service connections');

CREATE TABLE customer_accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    customer_id     UUID NOT NULL,
    account_number  VARCHAR(100) NOT NULL,
    account_type    VARCHAR(50) NOT NULL,
    status          VARCHAR(30) NOT NULL,
    opened_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    closed_at       TIMESTAMPTZ,
    CONSTRAINT uq_customer_accounts_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_customer_accounts_number UNIQUE (tenant_id, account_number),
    CONSTRAINT fk_customer_accounts_customer
        FOREIGN KEY (tenant_id, customer_id)
        REFERENCES customers (tenant_id, id),
    CONSTRAINT chk_customer_accounts_type CHECK (
        account_type IN ('WATER', 'SEWER', 'COMBINED')
    ),
    CONSTRAINT chk_customer_accounts_status CHECK (
        status IN ('ACTIVE', 'INACTIVE', 'CLOSED')
    )
);

CREATE INDEX idx_customer_accounts_customer ON customer_accounts (tenant_id, customer_id);

ALTER TABLE customer_accounts ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_accounts FORCE ROW LEVEL SECURITY;

CREATE POLICY customer_accounts_tenant_isolation ON customer_accounts
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE service_connections (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    customer_id             UUID NOT NULL,
    account_id              UUID NOT NULL,
    organization_unit_id    UUID NOT NULL,
    connection_number       VARCHAR(100) NOT NULL,
    service_type            VARCHAR(50) NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    service_address         TEXT,
    installed_at            TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_service_connections_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_service_connections_number UNIQUE (tenant_id, connection_number),
    CONSTRAINT fk_service_connections_customer
        FOREIGN KEY (tenant_id, customer_id)
        REFERENCES customers (tenant_id, id),
    CONSTRAINT fk_service_connections_account
        FOREIGN KEY (tenant_id, account_id)
        REFERENCES customer_accounts (tenant_id, id),
    CONSTRAINT fk_service_connections_org_unit
        FOREIGN KEY (tenant_id, organization_unit_id)
        REFERENCES organization_units (tenant_id, id),
    CONSTRAINT chk_service_connections_type CHECK (
        service_type IN ('POTABLE_WATER', 'SEWER', 'COMBINED')
    ),
    CONSTRAINT chk_service_connections_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'SUSPENDED', 'DISCONNECTED', 'CLOSED')
    )
);

CREATE INDEX idx_service_connections_customer ON service_connections (tenant_id, customer_id);
CREATE INDEX idx_service_connections_org ON service_connections (tenant_id, organization_unit_id);

ALTER TABLE service_connections ENABLE ROW LEVEL SECURITY;
ALTER TABLE service_connections FORCE ROW LEVEL SECURITY;

CREATE POLICY service_connections_tenant_isolation ON service_connections
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);