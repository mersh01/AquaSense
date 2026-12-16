-- FR-IOT-007 partial: quarantine failed telemetry with controlled replay after correction

INSERT INTO permissions (code, module, action, description) VALUES
    ('telemetry.replay', 'telemetry', 'replay', 'Replay or discard quarantined telemetry ingestion failures');

ALTER TABLE telemetry_ingestion_failures
    ADD COLUMN quarantine_payload JSONB,
    ADD COLUMN replay_status VARCHAR(30) NOT NULL DEFAULT 'QUARANTINED',
    ADD COLUMN replayed_at TIMESTAMPTZ,
    ADD COLUMN replayed_by_user_id UUID,
    ADD COLUMN replay_reading_id UUID,
    ADD COLUMN discarded_at TIMESTAMPTZ,
    ADD COLUMN discarded_by_user_id UUID;

ALTER TABLE telemetry_ingestion_failures
    ADD CONSTRAINT chk_telemetry_failures_replay_status CHECK (
        replay_status IN ('QUARANTINED', 'REPLAYED', 'DISCARDED')
    );

CREATE INDEX idx_telemetry_failures_tenant_replay_status
    ON telemetry_ingestion_failures (tenant_id, replay_status, received_at DESC);