-- Linked customers may update only their own contact details.
-- Existing CUSTOMER_PORTAL roles were created before this permission existed.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'portal.account.self.contact'
WHERE r.tenant_id IS NOT NULL
  AND r.code = 'CUSTOMER_PORTAL'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );
