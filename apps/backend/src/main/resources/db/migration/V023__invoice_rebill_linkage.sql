-- FR-BIL-007 partial: link re-issued invoices to the cancelled invoice they replace

ALTER TABLE invoices
    ADD COLUMN replaces_invoice_id UUID REFERENCES invoices (id);

CREATE UNIQUE INDEX uq_invoices_replaces_invoice_issued
    ON invoices (replaces_invoice_id)
    WHERE replaces_invoice_id IS NOT NULL AND status = 'ISSUED';

CREATE INDEX idx_invoices_replaces_invoice ON invoices (tenant_id, replaces_invoice_id)
    WHERE replaces_invoice_id IS NOT NULL;