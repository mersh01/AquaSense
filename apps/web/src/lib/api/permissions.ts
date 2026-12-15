const TENANT_HEADER = "x-tenant-id";

export type CurrentUserPermissions = {
  tenantId: string;
  permissionCodes: string[];
};

async function tenantFetch(
  tenantId: string,
  path: string,
): Promise<Response> {
  const headers = new Headers();
  headers.set(TENANT_HEADER, tenantId);
  return fetch(`/api/backend/${path}`, {
    headers,
    cache: "no-store",
  });
}

export async function fetchCurrentUserPermissions(
  tenantId: string,
): Promise<CurrentUserPermissions> {
  const response = await tenantFetch(tenantId, "users/me/permissions");
  if (!response.ok) {
    throw new Error(`Failed to load permissions (${response.status})`);
  }
  return response.json() as Promise<CurrentUserPermissions>;
}