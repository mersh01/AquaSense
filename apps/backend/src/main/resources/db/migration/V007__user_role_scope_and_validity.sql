ALTER TABLE user_roles
    ADD COLUMN access_scope VARCHAR(30) NOT NULL DEFAULT 'TENANT',
    ADD COLUMN valid_from TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    ADD COLUMN valid_until TIMESTAMPTZ;

ALTER TABLE user_roles
    ADD CONSTRAINT chk_user_roles_access_scope CHECK (
        access_scope IN ('TENANT', 'ORGANIZATION_UNIT', 'SUBTREE')
    );

ALTER TABLE user_roles
    ADD CONSTRAINT chk_user_roles_scope_unit_consistency CHECK (
        (access_scope = 'TENANT' AND organization_unit_id IS NULL)
        OR (access_scope IN ('ORGANIZATION_UNIT', 'SUBTREE') AND organization_unit_id IS NOT NULL)
    );