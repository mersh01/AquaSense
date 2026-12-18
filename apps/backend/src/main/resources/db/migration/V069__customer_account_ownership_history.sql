-- FR-CUS-006 partial: effective-dated customer account ownership with immutable history.

INSERT INTO permissions (code, module, action, description) VALUES
    ('customer.account.transfer', 'customer', 'transfer', 'Transfer customer account ownership with effective dating');

CREATE TABLE customer_account_ownership_history (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    account_id              UUID NOT NULL,
    customer_id             UUID NOT NULL,
    effective_from          TIMESTAMPTZ NOT NULL,
    effective_until         TIMESTAMPTZ,
    transfer_reason           TEXT,
    transferred_by_user_id  UUID,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_account_ownership_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES customer_accounts (tenant_id, id),
    CONSTRAINT fk_account_ownership_customer FOREIGN KEY (tenant_id, customer_id)
        REFERENCES customers (tenant_id, id),
    CONSTRAINT chk_account_ownership_dates CHECK (
        effective_until IS NULL OR effective_until > effective_from
    )
);

CREATE INDEX idx_account_ownership_account ON customer_account_ownership_history (tenant_id, account_id, effective_from);
CREATE UNIQUE INDEX uq_account_ownership_open
    ON customer_account_ownership_history (tenant_id, account_id)
    WHERE effective_until IS NULL;

ALTER TABLE customer_account_ownership_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_account_ownership_history FORCE ROW LEVEL SECURITY;

CREATE POLICY customer_account_ownership_history_isolation ON customer_account_ownership_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

INSERT INTO customer_account_ownership_history (tenant_id, account_id, customer_id, effective_from)
SELECT tenant_id, id, customer_id, opened_at
FROM customer_accounts;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'customer.account.transfer'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );