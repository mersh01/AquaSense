import { financialRequest } from "./financial";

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
  billedConsumption: string | number;
  issuedInvoiceCount: number;
  totalBilledAmount: string | number;
  totalPaidAmount: string | number;
  outstandingBilledAmount: string | number;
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
  signal?: AbortSignal,
): Promise<NationalIndicatorsReport> {
  return financialRequest(tenantId, "reports/national-indicators", { signal });
}

/** Platform operators only — requires ROLE_PLATFORM_OPERATOR, no tenant header. */
export async function getNationalIndicatorsAsPlatformOperator(): Promise<NationalIndicatorsReport> {
  return financialRequest(null, "platform/reports/national-indicators");
}

export async function getOperationalIndicators(
  tenantId: string,
  organizationUnitId?: string,
  signal?: AbortSignal,
): Promise<OperationalIndicators> {
  const qs = organizationUnitId
    ? `?organizationUnitId=${encodeURIComponent(organizationUnitId)}`
    : "";
  const result = await financialRequest<OperationalIndicators>(tenantId, `reports/indicators${qs}`, { signal });
  if (result.tenantId !== tenantId || result.organizationUnitId !== (organizationUnitId ?? null)) {
    throw new Error("Report scope does not match the selection.");
  }
  return result;
}
