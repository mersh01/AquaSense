-- FR-PAY-004 partial: provider statement reconciliation and per-payment reconcile records

INSERT INTO permissions (code, module, action, description) VALUES
    ('payment.reconcile', 'payment', 'reconcile', 'Import provider statements and reconcile payment transactions');

CREATE TABLE payment_statement_batches (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    provider                VARCHAR(100) NOT NULL,
    statement_reference     VARCHAR(200) NOT NULL,
    period_from             DATE NOT NULL,
    period_to               DATE NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    imported_by_user_id     UUID NOT NULL,
    imported_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    matched_at              TIMESTAMPTZ,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_statement_batches_status
        CHECK (status IN ('IMPORTED', 'PROCESSED')),
    CONSTRAINT uq_payment_statement_batches_reference
        UNIQUE (tenant_id, provider, statement_reference)
);

CREATE TABLE payment_statement_lines (
    id                          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id                   UUID NOT NULL REFERENCES tenants (id),
    batch_id                    UUID NOT NULL REFERENCES payment_statement_batches (id),
    line_number                 INTEGER NOT NULL,
    provider_reference          VARCHAR(200) NOT NULL,
    amount                      NUMERIC(20, 2) NOT NULL,
    currency_code               VARCHAR(3) NOT NULL,
    transaction_at              TIMESTAMPTZ NOT NULL,
    match_status                VARCHAR(30) NOT NULL,
    discrepancy_type            VARCHAR(50),
    matched_payment_id          UUID REFERENCES payment_transactions (id),
    created_at                  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_statement_lines_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_payment_statement_lines_match_status
        CHECK (match_status IN ('PENDING', 'MATCHED', 'DISCREPANCY')),
    CONSTRAINT uq_payment_statement_lines_batch_line UNIQUE (tenant_id, batch_id, line_number),
    CONSTRAINT uq_payment_statement_lines_batch_ref UNIQUE (tenant_id, batch_id, provider_reference)
);

CREATE TABLE payment_reconciliations (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    payment_transaction_id  UUID NOT NULL REFERENCES payment_transactions (id),
    reconciliation_reference VARCHAR(200) NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    notes                   TEXT,
    reconciled_by_user_id   UUID NOT NULL,
    reconciled_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_payment_reconciliations_status CHECK (status IN ('RECONCILED')),
    CONSTRAINT uq_payment_reconciliations_payment UNIQUE (tenant_id, payment_transaction_id)
);

CREATE INDEX idx_payment_statement_lines_batch ON payment_statement_lines (tenant_id, batch_id);

ALTER TABLE payment_statement_batches ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_statement_batches FORCE ROW LEVEL SECURITY;
ALTER TABLE payment_statement_lines ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_statement_lines FORCE ROW LEVEL SECURITY;
ALTER TABLE payment_reconciliations ENABLE ROW LEVEL SECURITY;
ALTER TABLE payment_reconciliations FORCE ROW LEVEL SECURITY;

CREATE POLICY payment_statement_batches_tenant_isolation ON payment_statement_batches
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY payment_statement_lines_tenant_isolation ON payment_statement_lines
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE POLICY payment_reconciliations_tenant_isolation ON payment_reconciliations
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'payment.reconcile'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );