-- FR-BIL-009 partial: tenant-configurable VAT on taxable subtotal; snapshot rate on invoice

ALTER TABLE invoices
    ADD COLUMN vat_rate_percent NUMERIC(5, 2) NOT NULL DEFAULT 0;

ALTER TABLE invoice_items DROP CONSTRAINT chk_invoice_items_type;
ALTER TABLE invoice_items ADD CONSTRAINT chk_invoice_items_type
    CHECK (item_type IN ('FIXED_CHARGE', 'CONSUMPTION', 'TAX'));

UPDATE tenant_settings
SET setting_value = setting_value || '{"billingVatRatePercent": 0}'::jsonb
WHERE setting_key = 'general'
  AND NOT (setting_value ? 'billingVatRatePercent');