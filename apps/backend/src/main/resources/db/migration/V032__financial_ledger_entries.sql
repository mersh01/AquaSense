-- Phase 9 partial: receivables and collections ledger (FR-PAY-006)

CREATE TABLE financial_ledger_entries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    customer_id         UUID NOT NULL,
    entry_type          VARCHAR(40) NOT NULL,
    signed_amount       NUMERIC(20, 2) NOT NULL,
    currency_code       VARCHAR(3) NOT NULL,
    source_module       VARCHAR(30) NOT NULL,
    source_entity_id    UUID NOT NULL,
    reference_code      VARCHAR(200) NOT NULL,
    effective_at        TIMESTAMPTZ NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_financial_ledger_signed_amount_nonzero CHECK (signed_amount <> 0),
    CONSTRAINT chk_financial_ledger_entry_type CHECK (
        entry_type IN (
            'INVOICE_RECEIVABLE',
            'INVOICE_RECEIVABLE_REVERSAL',
            'PAYMENT_COLLECTION',
            'PAYMENT_REFUND'
        )
    )
);

CREATE UNIQUE INDEX uq_financial_ledger_source_entry
    ON financial_ledger_entries (tenant_id, entry_type, source_module, source_entity_id);

CREATE INDEX idx_financial_ledger_tenant_customer_effective
    ON financial_ledger_entries (tenant_id, customer_id, effective_at DESC);

ALTER TABLE financial_ledger_entries ENABLE ROW LEVEL SECURITY;
ALTER TABLE financial_ledger_entries FORCE ROW LEVEL SECURITY;

CREATE POLICY financial_ledger_entries_tenant_isolation ON financial_ledger_entries
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);