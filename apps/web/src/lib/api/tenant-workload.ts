import { tenantRequest } from "./http";

export type TenantWorkloadLimits = {
  maxCustomers: number | null;
  maxServiceConnections: number | null;
  maxDevices: number | null;
  maxTenantMemberships: number | null;
};

export type TenantWorkloadUsage = {
  customers: number;
  serviceConnections: number;
  devices: number;
  tenantMemberships: number;
};

export type TenantWorkloadResourceStatus = "OK" | "NEAR_LIMIT" | "AT_LIMIT";

export type TenantWorkloadResourceHealth = {
  resource: string;
  usage: number;
  limit: number | null;
  utilizationPercent: number | null;
  status: TenantWorkloadResourceStatus;
};

export type TenantWorkloadSnapshot = {
  tenantId: string;
  limits: TenantWorkloadLimits;
  usage: TenantWorkloadUsage;
  resources: TenantWorkloadResourceHealth[];
};

export async function fetchTenantWorkload(tenantId: string, signal?: AbortSignal): Promise<TenantWorkloadSnapshot> {
  const result = await tenantRequest<TenantWorkloadSnapshot>(tenantId, "tenant/workload", { signal });
  if (result.tenantId !== tenantId) {
    throw new Error("Workload does not match the selected tenant.");
  }
  return result;
}