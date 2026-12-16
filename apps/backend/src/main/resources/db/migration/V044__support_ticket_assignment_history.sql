-- FR-SUP-002 partial: assignment, status history, resolution timestamps

ALTER TABLE support_tickets
    ADD COLUMN assigned_to UUID,
    ADD COLUMN resolved_at TIMESTAMPTZ,
    ADD COLUMN closed_at TIMESTAMPTZ;

CREATE INDEX idx_support_tickets_tenant_assignee ON support_tickets (tenant_id, assigned_to);

CREATE TABLE support_ticket_status_history (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id       UUID NOT NULL REFERENCES tenants (id),
    ticket_id       UUID NOT NULL,
    from_status     VARCHAR(30),
    to_status       VARCHAR(30) NOT NULL,
    changed_by      UUID NOT NULL,
    changed_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    notes           TEXT,
    CONSTRAINT fk_support_ticket_history_ticket FOREIGN KEY (tenant_id, ticket_id)
        REFERENCES support_tickets (tenant_id, id) ON DELETE CASCADE
);

CREATE INDEX idx_support_ticket_history_ticket ON support_ticket_status_history (tenant_id, ticket_id, changed_at);

ALTER TABLE support_ticket_status_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE support_ticket_status_history FORCE ROW LEVEL SECURITY;
CREATE POLICY support_ticket_history_tenant_isolation ON support_ticket_status_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);