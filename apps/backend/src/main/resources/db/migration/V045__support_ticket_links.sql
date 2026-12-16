-- FR-SUP-003 partial: link support tickets to invoices, devices, or work orders

CREATE TABLE support_ticket_links (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          UUID NOT NULL REFERENCES tenants (id),
    ticket_id          UUID NOT NULL,
    link_type          VARCHAR(30) NOT NULL,
    linked_entity_id   UUID NOT NULL,
    created_by         UUID NOT NULL,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_support_ticket_links_ticket FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES support_tickets (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT uq_support_ticket_links UNIQUE (tenant_id, ticket_id, link_type, linked_entity_id),
    CONSTRAINT chk_support_ticket_link_type CHECK (link_type IN ('INVOICE', 'DEVICE', 'WORK_ORDER'))
);

CREATE INDEX idx_support_ticket_links_ticket ON support_ticket_links (tenant_id, ticket_id);

ALTER TABLE support_ticket_links ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_ticket_links FORCE ROW LEVEL SECURITY;
CREATE POLICY support_ticket_links_tenant_isolation ON support_ticket_links
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);