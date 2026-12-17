-- KI-06: tenant isolation for platform tenant lifecycle requests (FR-TEN-002)

ALTER TABLE platform_tenant_lifecycle_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE platform_tenant_lifecycle_requests FORCE ROW LEVEL SECURITY;

CREATE POLICY platform_tenant_lifecycle_requests_tenant_isolation ON platform_tenant_lifecycle_requests
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);