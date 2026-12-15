-- Phase 9 partial: manual payment recording and invoice allocation (FR-PAY-001, FR-PAY-003)

INSERT INTO permissions (code, module, action, description) VALUES
    ('payment.read', 'payment', 'read', 'View payment transactions and allocations'),
    ('payment.record', 'payment', 'record', 'Record verified manual payments and allocate to invoices');

CREATE TABLE payment_transactions (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    customer_id         UUID NOT NULL,
    provider            VARCHAR(100) NOT NULL,
    provider_reference  VARCHAR(200) NOT NULL,
    idempotency_key     VARCHAR(200),
    amount              NUMERIC(20, 2) NOT NULL,
    currency_code       VARCHAR(3) NOT NULL,
    status              VARCHAR(30) NOT NULL,
    received_at         TIMESTAMPTZ NOT NULL,
    verified_at         TIMESTAMPTZ,
    recorded_by_user_id UUID NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_transactions_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payment_transactions_status CHECK (status IN ('PENDING', 'VERIFIED', 'FAILED'))
);

CREATE UNIQUE INDEX uq_payment_transactions_provider_ref
    ON payment_transactions (tenant_id, provider, provider_reference);
CREATE UNIQUE INDEX uq_payment_transactions_idempotency
    ON payment_transactions (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE TABLE payment_allocations (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    payment_transaction_id  UUID NOT NULL REFERENCES payment_transactions (id),
    invoice_id              UUID NOT NULL REFERENCES invoices (id),
    allocated_amount        NUMERIC(20, 2) NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_allocations_amount_positive CHECK (allocated_amount > 0),
    CONSTRAINT uq_payment_allocations_payment_invoice UNIQUE (tenant_id, payment_transaction_id, invoice_id)
);

CREATE INDEX idx_payment_transactions_tenant_customer
    ON payment_transactions (tenant_id, customer_id, created_at DESC);
CREATE INDEX idx_payment_allocations_invoice
    ON payment_allocations (tenant_id, invoice_id);

ALTER TABLE payment_transactions ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_transactions FORCE ROW LEVEL SECURITY;
ALTER TABLE payment_allocations ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_allocations FORCE ROW LEVEL SECURITY;

CREATE POLICY payment_transactions_tenant_isolation ON payment_transactions
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY payment_allocations_tenant_isolation ON payment_allocations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('payment.read', 'payment.record')
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'payment.read'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_MEMBER'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );