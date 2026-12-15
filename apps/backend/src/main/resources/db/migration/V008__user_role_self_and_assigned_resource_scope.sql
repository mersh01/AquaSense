ALTER TABLE user_roles DROP CONSTRAINT IF EXISTS chk_user_roles_access_scope;
ALTER TABLE user_roles DROP CONSTRAINT IF EXISTS chk_user_roles_scope_unit_consistency;

ALTER TABLE user_roles
    ADD COLUMN resource_type VARCHAR(100),
    ADD COLUMN resource_id UUID;

ALTER TABLE user_roles
    ADD CONSTRAINT chk_user_roles_access_scope CHECK (
        access_scope IN (
            'TENANT',
            'ORGANIZATION_UNIT',
            'SUBTREE',
            'SELF',
            'ASSIGNED_RESOURCE'
        )
    );

ALTER TABLE user_roles
    ADD CONSTRAINT chk_user_roles_scope_consistency CHECK (
        (
            access_scope IN ('TENANT', 'SELF')
            AND organization_unit_id IS NULL
            AND resource_id IS NULL
        )
        OR (
            access_scope IN ('ORGANIZATION_UNIT', 'SUBTREE')
            AND organization_unit_id IS NOT NULL
            AND resource_id IS NULL
        )
        OR (
            access_scope = 'ASSIGNED_RESOURCE'
            AND organization_unit_id IS NULL
            AND resource_type IS NOT NULL
            AND resource_id IS NOT NULL
        )
    );