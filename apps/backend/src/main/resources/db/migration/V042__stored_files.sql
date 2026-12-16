-- Tenant-private file metadata (object bytes in local or S3-compatible storage)

INSERT INTO permissions (code, module, action, description) VALUES
    ('file.read', 'file', 'read', 'Read and download tenant files'),
    ('file.upload', 'file', 'upload', 'Upload tenant files');

CREATE TABLE stored_files (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id           UUID NOT NULL REFERENCES tenants (id),
    original_filename   VARCHAR(255) NOT NULL,
    content_type        VARCHAR(100) NOT NULL,
    size_bytes          BIGINT NOT NULL,
    content_sha256      VARCHAR(64) NOT NULL,
    storage_backend     VARCHAR(30) NOT NULL,
    storage_key         VARCHAR(500) NOT NULL,
    uploaded_by         UUID NOT NULL,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_stored_files_tenant_id UNIQUE (tenant_id, id),
    CONSTRAINT chk_stored_files_backend CHECK (storage_backend IN ('LOCAL', 'S3')),
    CONSTRAINT chk_stored_files_size CHECK (size_bytes > 0 AND size_bytes <= 10485760)
);

CREATE INDEX idx_stored_files_tenant_created ON stored_files (tenant_id, created_at DESC);

ALTER TABLE stored_files ENABLE ROW LEVEL SECURITY;
ALTER TABLE stored_files FORCE ROW LEVEL SECURITY;
CREATE POLICY stored_files_tenant_isolation ON stored_files
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);