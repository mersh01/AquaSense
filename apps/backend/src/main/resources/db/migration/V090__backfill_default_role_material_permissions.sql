-- Existing tenants received material-request permissions on TENANT_MEMBER (V084)
-- without the matching TENANT_ADMIN grants. Staff invite then failed because an
-- administrator cannot delegate permissions they do not hold. Restore the
-- default role permission sets used when a tenant is first bootstrapped.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'inventory.material.read',
    'inventory.material.request',
    'inventory.material.approve',
    'inventory.material.handover',
    'inventory.material.receive',
    'inventory.material.return',
    'inventory.material.use'
)
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_ADMIN'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN (
    'inventory.material.read',
    'inventory.material.request',
    'inventory.material.receive',
    'inventory.material.return',
    'inventory.material.use'
)
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'TENANT_MEMBER'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );
