-- FR-SUP-001 partial: categorized support tickets for staff (customer portal deferred)

INSERT INTO permissions (code, module, action, description) VALUES
    ('support.ticket.read', 'support', 'read', 'View support tickets'),
    ('support.ticket.create', 'support', 'create', 'Create support tickets'),
    ('support.ticket.manage', 'support', 'manage', 'Update support tickets');

CREATE TABLE support_ticket_sequences (
    tenant_id   UUID PRIMARY KEY REFERENCES tenants (id),
    next_value  BIGINT NOT NULL DEFAULT 1,
    CONSTRAINT chk_support_ticket_sequences_positive CHECK (next_value >= 1)
);

CREATE TABLE support_tickets (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    ticket_number           VARCHAR(40) NOT NULL,
    customer_id             UUID NOT NULL,
    service_connection_id   UUID,
    organization_unit_id    UUID NOT NULL,
    category                VARCHAR(100) NOT NULL,
    subject                 VARCHAR(200) NOT NULL,
    description             TEXT NOT NULL,
    priority                VARCHAR(30) NOT NULL,
    status                  VARCHAR(30) NOT NULL,
    reported_by             UUID NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_support_tickets_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT uq_support_tickets_tenant_number UNIQUE (tenant_id, ticket_number),
    CONSTRAINT chk_support_tickets_priority CHECK (
        priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')
    ),
    CONSTRAINT chk_support_tickets_status CHECK (
        status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED')
    )
);

CREATE INDEX idx_support_tickets_tenant_status ON support_tickets (tenant_id, status);
CREATE INDEX idx_support_tickets_tenant_customer ON support_tickets (tenant_id, customer_id);

ALTER TABLE support_ticket_sequences ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_ticket_sequences FORCE ROW LEVEL SECURITY;
CREATE POLICY support_ticket_sequences_isolation ON support_ticket_sequences
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE support_tickets ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_tickets FORCE ROW LEVEL SECURITY;
CREATE POLICY support_tickets_tenant_isolation ON support_tickets
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);