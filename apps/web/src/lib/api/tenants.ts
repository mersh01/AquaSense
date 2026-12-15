export type MyTenantMembership = {
  tenantId: string;
  tenantName: string;
  tenantCode: string;
  membershipStatus: string;
};

export async function fetchMyTenants(): Promise<MyTenantMembership[]> {
  const response = await fetch("/api/backend/users/me/tenants", {
    cache: "no-store",
  });
  if (!response.ok) {
    throw new Error(`Failed to load tenant memberships (${response.status})`);
  }
  return response.json() as Promise<MyTenantMembership[]>;
}