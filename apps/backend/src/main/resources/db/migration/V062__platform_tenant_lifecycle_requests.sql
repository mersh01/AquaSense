-- FR-TEN-002: optional maker-checker for platform tenant suspend/activate

CREATE TABLE platform_tenant_lifecycle_requests (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    action                  VARCHAR(20) NOT NULL,
    status                  VARCHAR(20) NOT NULL,
    requested_by_principal  VARCHAR(255) NOT NULL,
    decided_by_principal    VARCHAR(255),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    decided_at              TIMESTAMPTZ,
    CONSTRAINT chk_ptlr_action CHECK (action IN ('SUSPEND', 'ACTIVATE')),
    CONSTRAINT chk_ptlr_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'))
);

CREATE UNIQUE INDEX uq_ptlr_pending_per_tenant_action
    ON platform_tenant_lifecycle_requests (tenant_id, action)
    WHERE status = 'PENDING';

CREATE INDEX idx_ptlr_status_created ON platform_tenant_lifecycle_requests (status, created_at DESC);