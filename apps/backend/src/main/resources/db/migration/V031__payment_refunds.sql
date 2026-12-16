-- Phase 9 partial: payment refunds and allocation reversals (FR-PAY-005)

INSERT INTO permissions (code, module, action, description) VALUES
    ('payment.refund', 'payment', 'refund', 'Process approved payment refunds and allocation reversals');

ALTER TABLE payment_transactions DROP CONSTRAINT chk_payment_transactions_status;
ALTER TABLE payment_transactions ADD CONSTRAINT chk_payment_transactions_status CHECK (
    status IN ('PENDING', 'VERIFIED', 'FAILED', 'PARTIALLY_REFUNDED', 'REFUNDED')
);

CREATE TABLE payment_refunds (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    payment_transaction_id  UUID NOT NULL REFERENCES payment_transactions (id),
    amount                  NUMERIC(20, 2) NOT NULL,
    reason                  VARCHAR(500) NOT NULL,
    idempotency_key         VARCHAR(200),
    refunded_by_user_id     UUID NOT NULL,
    refunded_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_refunds_amount_positive CHECK (amount > 0)
);

CREATE UNIQUE INDEX uq_payment_refunds_idempotency
    ON payment_refunds (tenant_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;

CREATE INDEX idx_payment_refunds_payment
    ON payment_refunds (tenant_id, payment_transaction_id, refunded_at DESC);

CREATE TABLE payment_refund_allocations (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    payment_refund_id   UUID NOT NULL REFERENCES payment_refunds (id),
    invoice_id          UUID NOT NULL REFERENCES invoices (id),
    reversed_amount     NUMERIC(20, 2) NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_refund_allocations_amount_positive CHECK (reversed_amount > 0)
);

CREATE INDEX idx_payment_refund_allocations_invoice
    ON payment_refund_allocations (tenant_id, invoice_id);

ALTER TABLE payment_refunds ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_refunds FORCE ROW LEVEL SECURITY;
ALTER TABLE payment_refund_allocations ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_refund_allocations FORCE ROW LEVEL SECURITY;

CREATE POLICY payment_refunds_tenant_isolation ON payment_refunds
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY payment_refund_allocations_tenant_isolation ON payment_refund_allocations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'payment.refund'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );