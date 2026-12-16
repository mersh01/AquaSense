-- Phase 7: Operational & Telemetry Alerts (FR-ALT-001, FR-ALT-002)

INSERT INTO permissions (code, module, action, description) VALUES
    ('alert.read', 'alert', 'read', 'View operational and telemetry alerts'),
    ('alert.create', 'alert', 'create', 'Raise operational and telemetry alerts'),
    ('alert.manage', 'alert', 'manage', 'Assign, acknowledge, escalate, and resolve alerts');

CREATE TABLE alerts (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id            UUID NOT NULL REFERENCES tenants (id),
    organization_unit_id UUID,
    alert_type           VARCHAR(60) NOT NULL,
    severity             VARCHAR(20) NOT NULL,
    status               VARCHAR(30) NOT NULL,
    dedupe_key           VARCHAR(200),
    title                VARCHAR(200) NOT NULL,
    description          TEXT,
    source_type          VARCHAR(50),
    source_id            UUID,
    assigned_to_user_id  UUID,
    acknowledged_by      UUID,
    acknowledged_at      TIMESTAMPTZ,
    escalated_at         TIMESTAMPTZ,
    resolved_by          UUID,
    resolved_at          TIMESTAMPTZ,
    resolution_notes     TEXT,
    occurrence_count     INT NOT NULL DEFAULT 1,
    first_occurred_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_occurred_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_alerts_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_alerts_severity CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT chk_alerts_status CHECK (status IN ('OPEN', 'ACKNOWLEDGED', 'ESCALATED', 'RESOLVED'))
);

CREATE UNIQUE INDEX uq_alerts_active_dedupe
    ON alerts (tenant_id, dedupe_key)
    WHERE dedupe_key IS NOT NULL AND status <> 'RESOLVED';

CREATE INDEX idx_alerts_tenant_status ON alerts (tenant_id, status, severity, last_occurred_at DESC);
CREATE INDEX idx_alerts_tenant_org ON alerts (tenant_id, organization_unit_id);

ALTER TABLE alerts ENABLE ROW LEVEL SECURITY;
ALTER TABLE alerts FORCE ROW LEVEL SECURITY;

CREATE POLICY alerts_tenant_isolation ON alerts
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE alert_history (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id     UUID NOT NULL REFERENCES tenants (id),
    alert_id      UUID NOT NULL,
    action        VARCHAR(30) NOT NULL,
    from_status   VARCHAR(30),
    to_status     VARCHAR(30),
    actor_user_id UUID,
    notes         TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_alert_history_alert
        FOREIGN KEY (tenant_id, alert_id) REFERENCES alerts (tenant_id, id) ON DELETE CASCADE,
    CONSTRAINT chk_alert_history_action CHECK (
        action IN ('CREATED', 'DEDUPLICATED', 'ASSIGNED', 'ACKNOWLEDGED', 'ESCALATED', 'RESOLVED')
    )
);

CREATE INDEX idx_alert_history_alert ON alert_history (tenant_id, alert_id, created_at ASC);

ALTER TABLE alert_history ENABLE ROW LEVEL SECURITY;
ALTER TABLE alert_history FORCE ROW LEVEL SECURITY;

CREATE POLICY alert_history_tenant_isolation ON alert_history
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
