import { ApiError, apiRequest, tenantFetch } from "./http";
import type { TenantWorkloadLimits, TenantWorkloadSnapshot } from "./tenant-workload";

export type {
  TenantWorkloadLimits, TenantWorkloadResourceHealth, TenantWorkloadResourceStatus,
  TenantWorkloadSnapshot, TenantWorkloadUsage,
} from "./tenant-workload";

// Platform operations use the authenticated operator, never an active tenant header.
const tenants = "platform/tenants";
const lifecycle = "platform/tenant-lifecycle-requests";

export type PlatformPublicInfo = {
  name: string;
  version: string;
  apiBasePath: string;
  tenantLifecycleRequiresApproval: boolean;
};

export type CreatePlatformTenantInput = {
  name: string;
  code: string;
  timezone: string;
  currencyCode: string;
};

export type PlatformTenant = CreatePlatformTenantInput & {
  id: string;
  status: string;
  contactEmail: string | null;
  contactPhone: string | null;
  nationalReportingParticipant: boolean;
};

export type TenantLifecycleRequest = {
  id: string;
  tenantId: string;
  action: string;
  status: string;
  requestedByPrincipal: string;
  decidedByPrincipal: string | null;
  createdAt: string;
  decidedAt: string | null;
};

export type GrantPlatformMembershipInput = {
  identityProviderId: string;
  email: string;
  fullName: string;
  initialRoleCode?: string;
};

export type PlatformPersonInput = {
  phone: string;
  email: string;
  fullName: string;
  password: string;
  initialRoleCode?: string;
};

export type PlatformPersonResult = {
  userId: string;
  phoneE164: string;
  created: boolean;
};

export type PlatformMember = {
  id: string;
  fullName: string | null;
  email: string | null;
};

export type PlatformMembershipResult = {
  id: string;
  tenantId: string;
  userId: string;
  status: string;
};

export function fetchPlatformPublicInfo() {
  return apiRequest<PlatformPublicInfo>("platform/info");
}

export function listPlatformTenants() {
  return apiRequest<PlatformTenant[]>(tenants);
}

export function createPlatformTenant(input: CreatePlatformTenantInput) {
  return apiRequest<PlatformTenant>(tenants, { method: "POST", body: JSON.stringify(input) });
}

export async function getPlatformTenantWorkload(id: string) {
  const snapshot = await apiRequest<TenantWorkloadSnapshot>(`${tenants}/${id}/workload`);
  if (snapshot.tenantId !== id) throw new Error("Workload does not match the selected utility.");
  return snapshot;
}

export function updatePlatformTenant(
  id: string,
  input: { name: string; contactEmail?: string; contactPhone?: string },
) {
  return apiRequest<PlatformTenant>(`${tenants}/${id}`, {
    method: "PATCH",
    body: JSON.stringify(input),
  });
}

export function updatePlatformTenantQuotas(id: string, limits: TenantWorkloadLimits) {
  return apiRequest<TenantWorkloadLimits>(`${tenants}/${id}/quotas`, {
    method: "PATCH", body: JSON.stringify(limits),
  });
}

export async function exportPlatformTenant(id: string): Promise<Blob> {
  // Keep the original JSON bytes, including the precision of financial values.
  const response = await tenantFetch(null, `${tenants}/${id}/export`);
  if (!response.ok) throw new ApiError(response.status, `Failed to export tenant (${response.status})`);
  return response.blob();
}

export function suspendPlatformTenant(id: string) {
  return apiRequest<PlatformTenant>(`${tenants}/${id}/suspend`, { method: "POST" });
}

export function activatePlatformTenant(id: string) {
  return apiRequest<PlatformTenant>(`${tenants}/${id}/activate`, { method: "POST" });
}

export function setNationalReportingParticipant(id: string, participant: boolean) {
  return apiRequest<PlatformTenant>(`${tenants}/${id}/national-reporting`, {
    method: "PATCH", body: JSON.stringify({ participant }),
  });
}

export function listPendingTenantLifecycleRequests() {
  return apiRequest<TenantLifecycleRequest[]>(lifecycle);
}

export function approveTenantLifecycleRequest(requestId: string) {
  return apiRequest<{ request: TenantLifecycleRequest; tenant: PlatformTenant }>(
    `${lifecycle}/${requestId}/approve`, { method: "POST" },
  );
}

export function rejectTenantLifecycleRequest(requestId: string) {
  return apiRequest<TenantLifecycleRequest>(`${lifecycle}/${requestId}/reject`, { method: "POST" });
}

export function grantPlatformTenantMembership(tenantId: string, input: GrantPlatformMembershipInput) {
  return apiRequest<PlatformMembershipResult>(`${tenants}/${tenantId}/memberships`, {
    method: "POST", body: JSON.stringify(input),
  });
}

export function listPlatformTenantMembers(tenantId: string) {
  return apiRequest<PlatformMember[]>(`${tenants}/${tenantId}/memberships`);
}

export function createPlatformOperator(input: PlatformPersonInput) {
  return apiRequest<PlatformPersonResult>("platform/operators", {
    method: "POST", body: JSON.stringify(input),
  });
}

export function createTenantAdministrator(tenantId: string, input: PlatformPersonInput) {
  return apiRequest<PlatformPersonResult>(`${tenants}/${tenantId}/administrators`, {
    method: "POST", body: JSON.stringify(input),
  });
}

export function revokePlatformTenantMembership(tenantId: string, userId: string) {
  return apiRequest<PlatformMembershipResult>(`${tenants}/${tenantId}/memberships/${userId}`, {
    method: "DELETE",
  });
}
