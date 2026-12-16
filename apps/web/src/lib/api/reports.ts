const TENANT_HEADER = "x-tenant-id";

async function tenantFetch(
  tenantId: string,
  path: string,
  init?: RequestInit,
): Promise<Response> {
  const headers = new Headers(init?.headers);
  headers.set(TENANT_HEADER, tenantId);
  return fetch(`/api/backend/${path}`, { ...init, headers, cache: "no-store" });
}

export type OperationalIndicators = {
  tenantId: string;
  organizationUnitId: string | null;
  totalCustomers: number;
  totalConnections: number;
  activeConnections: number;
  totalMeters: number;
  installedMeters: number;
  billedConsumption: string;
  issuedInvoiceCount: number;
  totalBilledAmount: string;
  totalPaidAmount: string;
  outstandingBilledAmount: string;
  openAlertCount: number;
  computedAt: string;
};

export type NationalIndicatorsReport = {
  computedAt: string;
  participatingTenantCount: number;
  totals: {
    totalCustomers: number;
    totalConnections: number;
    activeConnections: number;
    installedMeters: number;
    issuedInvoiceCount: number;
    totalBilledAmount: string;
    totalPaidAmount: string;
    outstandingBilledAmount: string;
    openAlertCount: number;
  };
  tenants: Array<{
    tenantId: string;
    tenantCode: string;
    tenantName: string;
    totalCustomers: number;
    totalConnections: number;
    activeConnections: number;
    installedMeters: number;
    issuedInvoiceCount: number;
    totalBilledAmount: string;
    totalPaidAmount: string;
    outstandingBilledAmount: string;
    openAlertCount: number;
  }>;
};

export async function getNationalIndicators(): Promise<NationalIndicatorsReport> {
  const res = await fetch("/api/backend/platform/reports/national-indicators", {
    cache: "no-store",
  });
  if (!res.ok) {
    throw new Error(`Failed to load national indicators (${res.status})`);
  }
  return res.json() as Promise<NationalIndicatorsReport>;
}

export async function getOperationalIndicators(
  tenantId: string,
  organizationUnitId?: string,
): Promise<OperationalIndicators> {
  const qs = organizationUnitId
    ? `?organizationUnitId=${encodeURIComponent(organizationUnitId)}`
    : "";
  const res = await tenantFetch(tenantId, `reports/indicators${qs}`);
  if (!res.ok) {
    throw new Error(`Failed to load operational indicators (${res.status})`);
  }
  return res.json();
}
