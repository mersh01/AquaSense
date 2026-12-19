-- Customer-visible conversation only. Internal notes stay in support_ticket_status_history.
CREATE TABLE support_ticket_messages (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL REFERENCES tenants(id),
    ticket_id UUID NOT NULL,
    author_id UUID NOT NULL REFERENCES users(id),
    author_type VARCHAR(12) NOT NULL CHECK (author_type IN ('CUSTOMER', 'STAFF')),
    operation_id UUID NOT NULL,
    body VARCHAR(2000) NOT NULL CHECK (length(trim(body)) > 0),
    photo_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    UNIQUE (tenant_id, ticket_id, author_id, operation_id),
    FOREIGN KEY (tenant_id, ticket_id) REFERENCES support_tickets(tenant_id, id),
    FOREIGN KEY (tenant_id, photo_id) REFERENCES stored_files(tenant_id, id)
);

CREATE INDEX ix_support_ticket_messages_history
    ON support_ticket_messages(tenant_id, ticket_id, created_at DESC, id DESC);
CREATE UNIQUE INDEX uq_support_ticket_messages_photo
    ON support_ticket_messages(tenant_id, photo_id) WHERE photo_id IS NOT NULL;

ALTER TABLE support_ticket_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_ticket_messages FORCE ROW LEVEL SECURITY;
CREATE POLICY support_ticket_messages_tenant ON support_ticket_messages
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
