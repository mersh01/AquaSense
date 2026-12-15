-- FR-BIL-008 partial: durable bulk issuance jobs with per-connection results

CREATE TABLE billing_bulk_issuance_jobs (
    id                     UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id              UUID NOT NULL REFERENCES tenants (id),
    billing_period_id      UUID NOT NULL REFERENCES billing_periods (id),
    tariff_plan_id         UUID NOT NULL REFERENCES tariff_plans (id),
    status                 VARCHAR(30) NOT NULL,
    page_size              INT NOT NULL,
    max_connections        INT NOT NULL,
    connections_processed  INT NOT NULL DEFAULT 0,
    issued_count           INT NOT NULL DEFAULT 0,
    skipped_count          INT NOT NULL DEFAULT 0,
    failed_count           INT NOT NULL DEFAULT 0,
    total_connection_pages INT,
    last_error             VARCHAR(500),
    created_at             TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    started_at             TIMESTAMPTZ,
    completed_at           TIMESTAMPTZ,
    CONSTRAINT chk_bulk_job_status CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'FAILED'))
);

CREATE TABLE billing_bulk_issuance_job_results (
    id                    UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id             UUID NOT NULL REFERENCES tenants (id),
    job_id                UUID NOT NULL REFERENCES billing_bulk_issuance_jobs (id) ON DELETE CASCADE,
    service_connection_id UUID NOT NULL,
    result_status         VARCHAR(20) NOT NULL,
    result_reason         VARCHAR(100),
    invoice_id            UUID,
    invoice_number        VARCHAR(100),
  CONSTRAINT chk_bulk_job_result_status CHECK (result_status IN ('ISSUED', 'SKIPPED', 'FAILED'))
);

CREATE INDEX idx_bulk_jobs_tenant_created ON billing_bulk_issuance_jobs (tenant_id, created_at DESC);
CREATE INDEX idx_bulk_job_results_job ON billing_bulk_issuance_job_results (job_id, service_connection_id);

ALTER TABLE billing_bulk_issuance_jobs ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_bulk_issuance_jobs FORCE ROW LEVEL SECURITY;

CREATE POLICY billing_bulk_issuance_jobs_isolation ON billing_bulk_issuance_jobs
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE billing_bulk_issuance_job_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE billing_bulk_issuance_job_results FORCE ROW LEVEL SECURITY;

CREATE POLICY billing_bulk_issuance_job_results_isolation ON billing_bulk_issuance_job_results
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);