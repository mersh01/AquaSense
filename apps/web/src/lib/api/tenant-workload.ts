const TENANT_HEADER = "x-tenant-id";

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

export async function fetchTenantWorkload(tenantId: string): Promise<TenantWorkloadSnapshot> {
  const res = await fetch("/api/backend/tenant/workload", {
    cache: "no-store",
    headers: { [TENANT_HEADER]: tenantId },
  });
  if (!res.ok) {
    throw new Error(`Failed to load workload (${res.status})`);
  }
  return res.json() as Promise<TenantWorkloadSnapshot>;
}