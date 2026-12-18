/** Platform-operator APIs (no tenant header). */

export type PlatformTenant = {
  id: string;
  name: string;
  code: string;
  status: string;
  timezone: string;
  currencyCode: string;
  contactEmail: string | null;
  contactPhone: string | null;
  nationalReportingParticipant: boolean;
};

async function platformFetch(path: string, init?: RequestInit): Promise<Response> {
  return fetch(`/api/backend/platform/tenants${path}`, {
    ...init,
    cache: "no-store",
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  });
}

export type PlatformPublicInfo = {
  name: string;
  version: string;
  apiBasePath: string;
  tenantLifecycleRequiresApproval: boolean;
};

export async function fetchPlatformPublicInfo(): Promise<PlatformPublicInfo> {
  const res = await fetch("/api/backend/platform/info", { cache: "no-store" });
  if (!res.ok) {
    throw new Error(`Failed to load platform info (${res.status})`);
  }
  return res.json() as Promise<PlatformPublicInfo>;
}

export async function listPlatformTenants(): Promise<PlatformTenant[]> {
  const res = await platformFetch("");
  if (!res.ok) {
    throw new Error(`Failed to load tenants (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant[]>;
}

export type CreatePlatformTenantInput = {
  name: string;
  code: string;
  timezone: string;
  currencyCode: string;
};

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

export async function getPlatformTenantWorkload(id: string): Promise<TenantWorkloadSnapshot> {
  const res = await platformFetch(`/${id}/workload`);
  if (!res.ok) {
    throw new Error(`Failed to load workload (${res.status})`);
  }
  return res.json() as Promise<TenantWorkloadSnapshot>;
}

export async function updatePlatformTenantQuotas(
  id: string,
  limits: TenantWorkloadLimits,
): Promise<TenantWorkloadLimits> {
  const res = await platformFetch(`/${id}/quotas`, {
    method: "PATCH",
    body: JSON.stringify(limits),
  });
  if (!res.ok) {
    throw new Error(`Failed to update quotas (${res.status})`);
  }
  return res.json() as Promise<TenantWorkloadLimits>;
}

export async function exportPlatformTenant(id: string): Promise<Blob> {
  const res = await platformFetch(`/${id}/export`, { method: "GET" });
  if (!res.ok) {
    throw new Error(`Failed to export tenant (${res.status})`);
  }
  return res.blob();
}

export async function createPlatformTenant(input: CreatePlatformTenantInput): Promise<PlatformTenant> {
  const res = await platformFetch("", {
    method: "POST",
    body: JSON.stringify(input),
  });
  if (!res.ok) {
    throw new Error(`Failed to create tenant (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

export async function suspendPlatformTenant(id: string): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/suspend`, { method: "POST" });
  if (!res.ok) {
    throw new Error(`Failed to suspend tenant (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

export async function activatePlatformTenant(id: string): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/activate`, { method: "POST" });
  if (!res.ok) {
    throw new Error(`Failed to activate tenant (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

export async function setNationalReportingParticipant(
  id: string,
  participant: boolean,
): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/national-reporting`, {
    method: "PATCH",
    body: JSON.stringify({ participant }),
  });
  if (!res.ok) {
    throw new Error(`Failed to update national reporting (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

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

export async function listPendingTenantLifecycleRequests(): Promise<TenantLifecycleRequest[]> {
  const res = await fetch("/api/backend/platform/tenant-lifecycle-requests", {
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`Failed to load lifecycle requests (${res.status})`);
  }
  return res.json() as Promise<TenantLifecycleRequest[]>;
}

export async function approveTenantLifecycleRequest(requestId: string): Promise<void> {
  const res = await fetch(`/api/backend/platform/tenant-lifecycle-requests/${requestId}/approve`, {
    method: "POST",
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`Failed to approve lifecycle request (${res.status})`);
  }
}

export async function rejectTenantLifecycleRequest(requestId: string): Promise<void> {
  const res = await fetch(`/api/backend/platform/tenant-lifecycle-requests/${requestId}/reject`, {
    method: "POST",
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`Failed to reject lifecycle request (${res.status})`);
  }
}

export type GrantPlatformMembershipInput = {
  identityProviderId: string;
  email: string;
  fullName: string;
  initialRoleCode: string;
};

export type PlatformMembershipResult = {
  id: string;
  tenantId: string;
  userId: string;
  status: string;
};

export async function grantPlatformTenantMembership(
  tenantId: string,
  input: GrantPlatformMembershipInput,
): Promise<PlatformMembershipResult> {
  const res = await platformFetch(`/${tenantId}/memberships`, {
    method: "POST",
    body: JSON.stringify(input),
  });
  if (!res.ok) {
    const text = await res.text().catch(() => "");
    let detail = text;
    try {
      const json = JSON.parse(text) as { detail?: string; message?: string };
      detail = json.detail ?? json.message ?? text;
    } catch {
      /* use raw text */
    }
    throw new Error(detail ? `${detail} (${res.status})` : `Failed to grant membership (${res.status})`);
  }
  return res.json() as Promise<PlatformMembershipResult>;
}