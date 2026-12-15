-- Billing charge preview (FR-BIL-003 partial)

INSERT INTO permissions (code, module, action, description) VALUES
    ('billing.preview.read', 'billing', 'read', 'Preview consumption-based charges before invoicing');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'billing.preview.read'
WHERE r.tenant_id IS NOT NULL
  AND r.code IN ('TENANT_ADMIN', 'TENANT_MEMBER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );