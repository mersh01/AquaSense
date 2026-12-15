-- FR-BIL-007 partial: immutable invoice credit/debit adjustments

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.invoice.adjust', 'billing', 'adjust', 'Apply credit or debit adjustments to issued invoices');

CREATE TABLE invoice_adjustments (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id         UUID NOT NULL REFERENCES tenants (id),
    invoice_id        UUID NOT NULL REFERENCES invoices (id),
    adjustment_type   VARCHAR(20) NOT NULL,
    amount            NUMERIC(20, 2) NOT NULL,
    reason            VARCHAR(500) NOT NULL,
    created_by_user_id UUID NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_invoice_adjustments_type CHECK (adjustment_type IN ('CREDIT', 'DEBIT')),
    CONSTRAINT chk_invoice_adjustments_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_invoice_adjustments_invoice ON invoice_adjustments (tenant_id, invoice_id, created_at);

ALTER TABLE invoice_adjustments ENABLE ROW LEVEL SECURITY;
ALTER TABLE invoice_adjustments FORCE ROW LEVEL SECURITY;

CREATE POLICY invoice_adjustments_tenant_isolation ON invoice_adjustments
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.invoice.adjust'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );