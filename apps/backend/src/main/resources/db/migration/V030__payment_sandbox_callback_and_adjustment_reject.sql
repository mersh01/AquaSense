-- FR-PAY-002 interim: sandbox callback HMAC secret in tenant settings (no production provider until OQ-07)
-- FR-BIL-007 partial: reject pending invoice adjustments

ALTER TABLE invoice_adjustments
    DROP CONSTRAINT IF EXISTS chk_invoice_adjustments_status;

ALTER TABLE invoice_adjustments
    ADD CONSTRAINT chk_invoice_adjustments_status
        CHECK (status IN ('PENDING', 'APPLIED', 'REJECTED'));

ALTER TABLE invoice_adjustments
    ADD COLUMN IF NOT EXISTS rejected_by_user_id UUID,
    ADD COLUMN IF NOT EXISTS rejected_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS rejection_reason VARCHAR(500);

UPDATE tenant_settings
SET setting_value = setting_value || '{"paymentSandboxCallbackSecret": ""}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'paymentSandboxCallbackSecret');