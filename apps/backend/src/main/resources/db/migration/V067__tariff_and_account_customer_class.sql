-- FR-BIL-001 partial: customer class on tariff plans and billing class on customer accounts

ALTER TABLE tariff_plans
    ADD COLUMN customer_class VARCHAR(50);

ALTER TABLE customer_accounts
    ADD COLUMN billing_customer_class VARCHAR(50);

CREATE INDEX idx_tariff_plans_tenant_customer_class
    ON tariff_plans (tenant_id, customer_class)
    WHERE customer_class IS NOT NULL;