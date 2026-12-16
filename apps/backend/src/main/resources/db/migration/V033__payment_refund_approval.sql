-- FR-PAY-005 / FR-IAM-009 partial: optional maker-checker on payment refunds

INSERT INTO permissions (code, module, action, description) VALUES
    ('payment.refund.approve', 'payment', 'approve', 'Approve or reject pending payment refunds');

ALTER TABLE payment_refunds
    ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'COMPLETED';

ALTER TABLE payment_refunds
    ADD COLUMN approved_by_user_id UUID,
    ADD COLUMN approved_at TIMESTAMPTZ,
    ADD COLUMN rejected_by_user_id UUID,
    ADD COLUMN rejected_at TIMESTAMPTZ,
    ADD COLUMN rejection_reason VARCHAR(500);

ALTER TABLE payment_refunds
    ADD CONSTRAINT chk_payment_refunds_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'REJECTED'));

UPDATE payment_refunds
SET status = 'COMPLETED',
    approved_by_user_id = refunded_by_user_id,
    approved_at = refunded_at
WHERE status = 'COMPLETED';

UPDATE tenant_settings
SET setting_value = setting_value || '{"paymentRefundsRequireApproval": false}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'paymentRefundsRequireApproval');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'payment.refund.approve'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );