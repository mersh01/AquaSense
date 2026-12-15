-- Phase 4: customers (FR-CUS-001)

INSERT INTO permissions (code, module, action, description) VALUES
    ('customer.read', 'customer', 'read', 'View customers'),
    ('customer.create', 'customer', 'create', 'Register customers'),
    ('customer.update', 'customer', 'update', 'Update customer profiles');

CREATE TABLE customers (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    customer_number VARCHAR(100) NOT NULL,
    customer_type   VARCHAR(50) NOT NULL,
    full_name       VARCHAR(200) NOT NULL,
    phone           VARCHAR(30),
    email           VARCHAR(255),
    address         TEXT,
    status          VARCHAR(30) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_customers_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_customers_tenant_number UNIQUE (tenant_id, customer_number),
    CONSTRAINT chk_customers_type CHECK (
        customer_type IN ('INDIVIDUAL', 'BUSINESS', 'INSTITUTION', 'GOVERNMENT')
    ),
    CONSTRAINT chk_customers_status CHECK (
        status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')
    )
);

CREATE INDEX idx_customers_tenant_name ON customers (tenant_id, full_name);
CREATE INDEX idx_customers_tenant_number ON customers (tenant_id, customer_number);

ALTER TABLE customers ENABLE ROW LEVEL SECURITY;
ALTER TABLE customers FORCE ROW LEVEL SECURITY;

CREATE POLICY customers_tenant_isolation ON customers
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);