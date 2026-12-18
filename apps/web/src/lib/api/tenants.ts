import { apiRequest } from "@/lib/api/http";

export type MyTenantMembership = {
  tenantId: string;
  tenantName: string;
  tenantCode: string;
  membershipStatus: string;
};

export async function fetchMyTenants(): Promise<MyTenantMembership[]> {
  return apiRequest<MyTenantMembership[]>("users/me/tenants");
}
