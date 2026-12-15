-- FR-BIL-007 partial: invoice cancellation and rebill support (one ISSUED invoice per period+connection)

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.invoice.cancel', 'billing', 'cancel', 'Cancel issued invoices that have no payments');

ALTER TABLE invoices
    ADD COLUMN cancelled_at TIMESTAMPTZ,
    ADD COLUMN cancellation_reason VARCHAR(500);

ALTER TABLE invoices DROP CONSTRAINT uq_invoices_period_connection;

CREATE UNIQUE INDEX uq_invoices_period_connection_issued
    ON invoices (tenant_id, billing_period_id, service_connection_id)
    WHERE status = 'ISSUED';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.invoice.cancel'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );