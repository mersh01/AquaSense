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

export type MetricDefinition = {
  code: string;
  label: string;
  description: string;
  unit: string;
  dataSource: string;
};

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
  coverageScope?: string;
  coverageDescription?: string;
  consumptionUnit?: string;
  currencyCode?: string;
  metricDefinitions?: MetricDefinition[];
};

export type NationalIndicatorsReport = {
  computedAt: string;
  participatingTenantCount: number;
  coverageScope?: string;
  coverageDescription?: string;
  consumptionUnit?: string;
  currencyCode?: string;
  currencyNote?: string;
  metricDefinitions?: MetricDefinition[];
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

export async function getNationalIndicatorsForTenant(
  tenantId: string,
): Promise<NationalIndicatorsReport> {
  const res = await tenantFetch(tenantId, "reports/national-indicators");
  if (!res.ok) {
    throw new Error(`Failed to load national indicators (${res.status})`);
  }
  return res.json() as Promise<NationalIndicatorsReport>;
}

/** Platform operators only — requires ROLE_PLATFORM_OPERATOR, no tenant header. */
export async function getNationalIndicatorsAsPlatformOperator(): Promise<NationalIndicatorsReport> {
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
