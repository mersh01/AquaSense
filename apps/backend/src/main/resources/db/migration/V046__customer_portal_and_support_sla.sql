-- FR-SUP-001 partial: customer user linkage for self-service tickets
-- FR-SUP-004 partial: SLA due timestamps on support tickets

INSERT INTO permissions (code, module, action, description) VALUES
    ('support.ticket.self.read', 'support', 'read', 'View own support tickets as a customer'),
    ('support.ticket.self.create', 'support', 'create', 'Create own support tickets as a customer');

CREATE TABLE customer_user_links (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID NOT NULL REFERENCES tenants (id),
    user_id     UUID NOT NULL,
    customer_id UUID NOT NULL,
    status      VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_customer_user_links_tenant_user UNIQUE (tenant_id, user_id),
    CONSTRAINT chk_customer_user_links_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_customer_user_links_customer ON customer_user_links (tenant_id, customer_id);

ALTER TABLE customer_user_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_user_links FORCE ROW LEVEL SECURITY;
CREATE POLICY customer_user_links_tenant_isolation ON customer_user_links
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE support_tickets
    ADD COLUMN first_responded_at TIMESTAMPTZ,
    ADD COLUMN sla_response_due_at TIMESTAMPTZ,
    ADD COLUMN sla_resolution_due_at TIMESTAMPTZ;

CREATE INDEX idx_support_tickets_sla_response ON support_tickets (tenant_id, sla_response_due_at)
    WHERE first_responded_at IS NULL AND status NOT IN ('CLOSED', 'RESOLVED');

CREATE INDEX idx_support_tickets_sla_resolution ON support_tickets (tenant_id, sla_resolution_due_at)
    WHERE resolved_at IS NULL AND status NOT IN ('CLOSED');