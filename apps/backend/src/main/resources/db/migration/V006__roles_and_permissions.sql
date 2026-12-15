-- Phase 3: configurable roles and permissions (FR-IAM-003..005)

CREATE TABLE permissions (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code        VARCHAR(150) NOT NULL,
    module      VARCHAR(100) NOT NULL,
    action      VARCHAR(100) NOT NULL,
    description TEXT,
    CONSTRAINT uq_permissions_code UNIQUE (code)
);

CREATE TABLE roles (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id   UUID REFERENCES tenants (id),
    name        VARCHAR(100) NOT NULL,
    code        VARCHAR(100) NOT NULL,
    description TEXT,
    status      VARCHAR(30) NOT NULL,
  CONSTRAINT chk_roles_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE UNIQUE INDEX uq_roles_platform_code ON roles (code) WHERE tenant_id IS NULL;
CREATE UNIQUE INDEX uq_roles_tenant_code ON roles (tenant_id, code) WHERE tenant_id IS NOT NULL;

CREATE TABLE role_permissions (
    role_id         UUID NOT NULL REFERENCES roles (id) ON DELETE CASCADE,
    permission_id   UUID NOT NULL REFERENCES permissions (id),
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_roles (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id               UUID NOT NULL REFERENCES tenants (id),
    user_id                 UUID NOT NULL REFERENCES users (id),
    role_id                 UUID NOT NULL REFERENCES roles (id),
    organization_unit_id    UUID,
    assigned_by             UUID REFERENCES users (id),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_user_roles_assignment UNIQUE (tenant_id, user_id, role_id, organization_unit_id)
);

CREATE INDEX idx_user_roles_user ON user_roles (tenant_id, user_id);
CREATE INDEX idx_roles_tenant ON roles (tenant_id);

INSERT INTO permissions (code, module, action, description) VALUES
    ('organization.read', 'organization', 'read', 'View organization levels and units'),
    ('organization.manage', 'organization', 'manage', 'Create and update organization structure'),
    ('tenant.settings.read', 'tenant', 'read', 'View tenant settings'),
    ('tenant.settings.manage', 'tenant', 'manage', 'Update tenant settings'),
    ('role.read', 'authorization', 'read', 'View roles and permission catalog'),
    ('role.manage', 'authorization', 'manage', 'Manage roles and assignments'),
    ('tenant.membership.manage', 'identity', 'manage', 'Grant tenant memberships'),
    ('platform.tenant.manage', 'platform', 'manage', 'Platform tenant administration');

ALTER TABLE roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE roles FORCE ROW LEVEL SECURITY;

CREATE POLICY roles_tenant_isolation ON roles
    USING (
        tenant_id IS NULL
        OR tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
    )
    WITH CHECK (
        tenant_id IS NULL
        OR tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
    );

ALTER TABLE user_roles ENABLE ROW LEVEL SECURITY;
ALTER TABLE user_roles FORCE ROW LEVEL SECURITY;

CREATE POLICY user_roles_isolation ON user_roles
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE role_permissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE role_permissions FORCE ROW LEVEL SECURITY;

CREATE POLICY role_permissions_tenant_isolation ON role_permissions
    USING (
        EXISTS (
            SELECT 1
            FROM roles r
            WHERE r.id = role_permissions.role_id
              AND (
                  r.tenant_id IS NULL
                  OR r.tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
              )
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1
            FROM roles r
            WHERE r.id = role_permissions.role_id
              AND (
                  r.tenant_id IS NULL
                  OR r.tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
              )
        )
    );