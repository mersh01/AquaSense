ALTER TABLE billing_bulk_issuance_jobs
    ADD COLUMN IF NOT EXISTS last_heartbeat_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS active_worker_id UUID;