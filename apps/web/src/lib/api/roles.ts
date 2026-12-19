import { tenantRequest } from "@/lib/api/http";

export type RoleSummary = {
  id: string;
  name: string;
  code: string;
  description: string | null;
  status: string;
};

export type PermissionDefinition = {
  code: string;
  module: string;
  action: string;
  description: string | null;
};

export type TenantMemberSummary = {
  id: string;
  fullName: string | null;
  email: string | null;
};

export type RoleScope = "TENANT" | "ORGANIZATION_UNIT" | "SUBTREE" | "SELF" | "ASSIGNED_RESOURCE";

export type UserRoleAssignment = {
  id: string;
  userId: string;
  roleId: string;
  accessScope: string;
  organizationUnitId: string | null;
  validFrom: string | null;
  validUntil: string | null;
};

export async function listRoles(tenantId: string): Promise<RoleSummary[]> {
  return tenantRequest<RoleSummary[]>(tenantId, "roles");
}

export async function createRole(
  tenantId: string,
  payload: { name: string; code: string; description?: string },
): Promise<RoleSummary> {
  return tenantRequest<RoleSummary>(tenantId, "roles", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function listRolePermissions(
  tenantId: string,
  roleId: string,
): Promise<string[]> {
  return tenantRequest<string[]>(tenantId, `roles/${roleId}/permissions`);
}

export async function replaceRolePermissions(
  tenantId: string,
  roleId: string,
  permissionCodes: string[],
): Promise<void> {
  await tenantRequest<void>(tenantId, `roles/${roleId}/permissions`, {
    method: "PUT",
    body: JSON.stringify({ permissionCodes }),
  });
}

export async function listPermissionCatalog(
  tenantId: string,
): Promise<PermissionDefinition[]> {
  return tenantRequest<PermissionDefinition[]>(tenantId, "permissions");
}

export async function listTenantMembers(
  tenantId: string,
): Promise<TenantMemberSummary[]> {
  return tenantRequest<TenantMemberSummary[]>(tenantId, "tenant/members");
}

export async function listUserRoleAssignments(
  tenantId: string,
  userId?: string,
): Promise<UserRoleAssignment[]> {
  const query = userId ? `?userId=${encodeURIComponent(userId)}` : "";
  return tenantRequest<UserRoleAssignment[]>(tenantId, `user-roles${query}`);
}

export async function assignUserRole(
  tenantId: string,
  payload: {
    userId: string;
    roleId: string;
    accessScope: RoleScope;
    organizationUnitId?: string | null;
    resourceType?: string;
    resourceId?: string;
    validFrom?: string | null;
    validUntil?: string | null;
  },
): Promise<{ id: string; userId: string; roleId: string }> {
  return tenantRequest(tenantId, "user-roles", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}

export async function revokeUserRole(
  tenantId: string,
  assignmentId: string,
): Promise<void> {
  await tenantRequest<void>(tenantId, `user-roles/${assignmentId}`, {
    method: "DELETE",
  });
}
