-- Phase 8: invoice issuance with calculation snapshots (FR-BIL-004 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.invoice.read', 'billing', 'read', 'View invoices'),
    ('billing.invoice.issue', 'billing', 'issue', 'Issue invoices for billing periods');

CREATE TABLE billing_invoice_sequences (
    tenant_id   UUID PRIMARY KEY REFERENCES tenants (id),
    next_value  BIGINT NOT NULL DEFAULT 1,
    CONSTRAINT chk_billing_invoice_sequences_positive CHECK (next_value >= 1)
);

CREATE TABLE invoices (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id             UUID NOT NULL REFERENCES tenants (id),
    customer_id           UUID NOT NULL,
    customer_account_id   UUID NOT NULL,
    service_connection_id UUID NOT NULL,
    billing_period_id     UUID NOT NULL REFERENCES billing_periods (id),
    device_id             UUID NOT NULL,
    tariff_plan_id        UUID NOT NULL REFERENCES tariff_plans (id),
    invoice_number        VARCHAR(100) NOT NULL,
    issue_date            DATE NOT NULL,
    due_date              DATE NOT NULL,
    subtotal              NUMERIC(20, 2) NOT NULL,
    tax_amount            NUMERIC(20, 2) NOT NULL DEFAULT 0,
    total_amount          NUMERIC(20, 2) NOT NULL,
    paid_amount           NUMERIC(20, 2) NOT NULL DEFAULT 0,
    currency_code         VARCHAR(3) NOT NULL,
    status                VARCHAR(30) NOT NULL,
    tariff_code           VARCHAR(100) NOT NULL,
    tariff_name           VARCHAR(150) NOT NULL,
    consumption_unit      VARCHAR(20),
    billable_consumption  NUMERIC(20, 6) NOT NULL,
    unit_price            NUMERIC(20, 6) NOT NULL,
    fixed_charge          NUMERIC(20, 6) NOT NULL,
    measured_from         TIMESTAMPTZ NOT NULL,
    measured_to           TIMESTAMPTZ NOT NULL,
    created_at            TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_invoices_tenant_number UNIQUE (tenant_id, invoice_number),
    CONSTRAINT uq_invoices_period_connection UNIQUE (tenant_id, billing_period_id, service_connection_id),
    CONSTRAINT chk_invoices_status CHECK (status IN ('ISSUED', 'CANCELLED'))
);

CREATE TABLE invoice_items (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id     UUID NOT NULL REFERENCES tenants (id),
    invoice_id    UUID NOT NULL REFERENCES invoices (id) ON DELETE CASCADE,
    line_number   INT NOT NULL,
    description   VARCHAR(255) NOT NULL,
    quantity      NUMERIC(20, 6) NOT NULL,
    unit_price    NUMERIC(20, 6) NOT NULL,
    amount        NUMERIC(20, 2) NOT NULL,
    item_type     VARCHAR(50) NOT NULL,
    CONSTRAINT uq_invoice_items_line UNIQUE (invoice_id, line_number),
    CONSTRAINT chk_invoice_items_type CHECK (item_type IN ('FIXED_CHARGE', 'CONSUMPTION'))
);

CREATE INDEX idx_invoices_tenant_period ON invoices (tenant_id, billing_period_id);
CREATE INDEX idx_invoices_connection ON invoices (tenant_id, service_connection_id);

ALTER TABLE billing_invoice_sequences ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_invoice_sequences FORCE ROW LEVEL SECURITY;

CREATE POLICY billing_invoice_sequences_isolation ON billing_invoice_sequences
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE invoices ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoices FORCE ROW LEVEL SECURITY;

CREATE POLICY invoices_tenant_isolation ON invoices
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE invoice_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice_items FORCE ROW LEVEL SECURITY;

CREATE POLICY invoice_items_tenant_isolation ON invoice_items
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.invoice.read'
WHERE r.tenant_id IS NOT NULL
  AND r.code IN ('TENANT_ADMIN', 'TENANT_MEMBER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.invoice.issue'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );