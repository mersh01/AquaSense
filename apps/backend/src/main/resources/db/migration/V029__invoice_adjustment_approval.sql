-- FR-BIL-007 partial: optional maker-checker on invoice adjustments

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.invoice.adjust.approve', 'billing', 'approve', 'Approve pending invoice adjustments');

ALTER TABLE invoice_adjustments
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'APPLIED';

ALTER TABLE invoice_adjustments
    ADD COLUMN approved_by_user_id UUID,
    ADD COLUMN approved_at TIMESTAMPTZ;

ALTER TABLE invoice_adjustments
    ADD CONSTRAINT chk_invoice_adjustments_status
        CHECK (status IN ('PENDING', 'APPLIED'));

UPDATE tenant_settings
SET setting_value = setting_value || '{"billingAdjustmentsRequireApproval": false}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'billingAdjustmentsRequireApproval');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.invoice.adjust.approve'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );