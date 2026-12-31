import { financialRequest, pageParams, type FinancialPage } from "./financial";

export type BillingPeriod = {
  id: string;
  name: string;
  startDate: string;
  endDate: string;
  status: string;
  createdAt: string;
};

export type PagedBillingPeriods = FinancialPage<BillingPeriod>;

export function listBillingPeriods(tenantId: string, page = 0, size = 20) {
  return financialRequest<PagedBillingPeriods>(tenantId, `billing-periods?${pageParams({ page, size })}`);
}

export function createBillingPeriod(tenantId: string, body: Pick<BillingPeriod, "name" | "startDate" | "endDate">) {
  return financialRequest<BillingPeriod>(tenantId, "billing-periods", { method: "POST", body });
}

export function closeBillingPeriod(tenantId: string, periodId: string) {
  return financialRequest<BillingPeriod>(tenantId, `billing-periods/${periodId}/close`, { method: "POST" });
}

export type TariffPlanSummary = {
  id: string;
  name: string;
  code: string;
  status: string;
  effectiveFrom: string;
  effectiveUntil: string | null;
  customerClass: string | null;
  createdAt: string;
};

export type PagedTariffPlans = FinancialPage<TariffPlanSummary>;

export type TariffRuleSummary = {
  id: string;
  minimumUsage: string;
  maximumUsage: string | null;
  unitPrice: string;
  fixedCharge: string | null;
  calculationType: string;
};

export type TariffPlanDetail = {
  plan: TariffPlanSummary;
  rules: TariffRuleSummary[];
};

export function getTariffPlan(tenantId: string, tariffPlanId: string) {
  return financialRequest<TariffPlanDetail>(tenantId, `tariff-plans/${tariffPlanId}`);
}

export function listTariffPlans(tenantId: string, page = 0, size = 20) {
  return financialRequest<PagedTariffPlans>(tenantId, `tariff-plans?${pageParams({ page, size })}`);
}

export type TariffTierInput = {
  minimumUsage: string;
  maximumUsage?: string;
  unitPrice: string;
};

export type CreateTariffVersionInput = {
  effectiveFrom: string;
  unitPrice?: string;
  fixedCharge?: string;
  name?: string;
  tiers?: TariffTierInput[];
};

export type CreateTariffPlanInput = CreateTariffVersionInput & {
  name: string;
  code: string;
  customerClass?: string;
};

export async function createTariffPlan(tenantId: string, body: CreateTariffPlanInput) {
  const result = await financialRequest<TariffPlanDetail>(tenantId, "tariff-plans", { method: "POST", body });
  return result.plan;
}

export async function createTariffPlanVersion(tenantId: string, tariffPlanId: string, body: CreateTariffVersionInput) {
  const result = await financialRequest<TariffPlanDetail>(tenantId, `tariff-plans/${tariffPlanId}/versions`, {
    method: "POST", body,
  });
  return result.plan;
}

export type InvoiceSummary = {
  id: string;
  invoiceNumber: string;
  billingPeriodId: string;
  serviceConnectionId: string;
  issueDate: string;
  dueDate: string;
  totalAmount: string;
  paidAmount: string;
  balanceDue: string;
  currencyCode: string;
  status: string;
  createdAt: string;
};

export type PagedInvoices = FinancialPage<InvoiceSummary>;

export type InvoiceItem = {
  id: string;
  lineNumber: number;
  description: string;
  quantity: string;
  unitPrice: string;
  amount: string;
  itemType: string;
};

export type InvoiceAdjustment = {
  id: string;
  adjustmentType: "CREDIT" | "DEBIT";
  amount: string;
  reason: string;
  status: string;
  createdByUserId: string;
  createdAt: string;
  approvedByUserId: string | null;
  approvedAt: string | null;
  rejectedByUserId: string | null;
  rejectedAt: string | null;
  rejectionReason: string | null;
};

export type ChargePreview = {
  billingPeriodId: string;
  deviceId: string;
  tariffPlanId: string;
  subtotal: string;
  taxAmount: string;
  vatRatePercent: string;
  totalAmount: string;
  tariffCode: string;
  tariffName: string;
  consumptionUnit: string | null;
  billableConsumption: string;
  unitPrice: string;
  fixedCharge: string;
  measuredFrom: string;
  measuredTo: string;
};

export type InvoiceDetail = InvoiceSummary & ChargePreview & {
  replacesInvoiceId: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
  adjustments: InvoiceAdjustment[];
  customerId: string;
  customerAccountId: string;
  items: InvoiceItem[];
  billingPeriodName?: string | null;
  connectionNumber?: string | null;
  replacesInvoiceNumber?: string | null;
};

export type IssueInvoiceInput = {
  tariffPlanId: string;
  billingPeriodId: string;
  serviceConnectionId: string;
  issueDate?: string;
  dueDate?: string;
  replacesInvoiceId?: string;
};

export function getChargePreview(
  tenantId: string,
  input: Pick<IssueInvoiceInput, "billingPeriodId" | "tariffPlanId" | "serviceConnectionId">,
) {
  return financialRequest<ChargePreview>(tenantId, `billing/charge-preview?${new URLSearchParams(input)}`);
}

export function listInvoices(
  tenantId: string,
  options?: { page?: number; size?: number; billingPeriodId?: string; customerId?: string; q?: string },
) {
  const params = pageParams(options);
  if (options?.billingPeriodId) params.set("billingPeriodId", options.billingPeriodId);
  if (options?.q?.trim()) params.set("q", options.q.trim());
  return financialRequest<PagedInvoices>(tenantId, `billing/invoices?${params}`);
}

export function getInvoice(tenantId: string, invoiceId: string) {
  return financialRequest<InvoiceDetail>(tenantId, `billing/invoices/${encodeURIComponent(invoiceId)}`);
}

export function issueInvoice(tenantId: string, body: IssueInvoiceInput) {
  return financialRequest<InvoiceDetail>(tenantId, "billing/invoices", { method: "POST", body });
}

export function cancelInvoice(tenantId: string, invoiceId: string, reason: string) {
  return financialRequest<InvoiceDetail>(tenantId, `billing/invoices/${invoiceId}/cancel`, {
    method: "POST", body: { reason },
  });
}

export function createInvoiceAdjustment(
  tenantId: string, invoiceId: string, body: Pick<InvoiceAdjustment, "adjustmentType" | "amount" | "reason">,
) {
  return financialRequest<InvoiceAdjustment>(tenantId, `billing/invoices/${invoiceId}/adjustments`, {
    method: "POST", body,
  });
}

export function approveInvoiceAdjustment(tenantId: string, invoiceId: string, adjustmentId: string) {
  return financialRequest<InvoiceAdjustment>(
    tenantId, `billing/invoices/${invoiceId}/adjustments/${adjustmentId}/approve`, { method: "POST" },
  );
}

export function rejectInvoiceAdjustment(tenantId: string, invoiceId: string, adjustmentId: string, reason: string) {
  return financialRequest<InvoiceAdjustment>(
    tenantId, `billing/invoices/${invoiceId}/adjustments/${adjustmentId}/reject`, { method: "POST", body: { reason } },
  );
}

export type IssuanceException = {
  serviceConnectionId: string;
  customerId: string;
  customerAccountId: string;
  organizationUnitId: string;
  connectionStatus: string;
  exceptionCodes: string[];
  connectionNumber?: string | null;
};

export type IssuanceExceptionReport = {
  billingPeriodId: string;
  billingPeriodName: string;
  page: number;
  size: number;
  scannedConnections: number;
  totalPages: number;
  exceptions: IssuanceException[];
};

export function fetchIssuanceExceptions(tenantId: string, billingPeriodId: string, page = 0, size = 50) {
  const params = pageParams({ page, size });
  params.set("billingPeriodId", billingPeriodId);
  return financialRequest<IssuanceExceptionReport>(tenantId, `billing/issuance-exceptions?${params}`);
}

export type BulkIssueConnectionResult = {
  serviceConnectionId: string;
  status: string;
  reason: string | null;
  invoiceId: string | null;
  invoiceNumber: string | null;
  connectionNumber?: string | null;
};

export type BulkIssueReport = {
  billingPeriodId: string;
  billingPeriodName: string;
  tariffPlanId: string;
  page: number;
  size: number;
  totalConnections: number;
  totalPages: number;
  issuedCount: number;
  skippedCount: number;
  failedCount: number;
  results: BulkIssueConnectionResult[];
};

export type BulkIssueInput = {
  tariffPlanId: string;
  billingPeriodId: string;
  issueDate?: string;
  dueDate?: string;
  page?: number;
  size?: number;
};

export type BulkIssuanceJob = {
  id: string;
  billingPeriodId: string;
  tariffPlanId: string;
  status: string;
  pageSize: number;
  maxConnections: number;
  connectionsProcessed: number;
  issuedCount: number;
  skippedCount: number;
  failedCount: number;
  totalConnectionPages: number | null;
  lastError: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
};

export function getBulkIssuanceJob(tenantId: string, jobId: string) {
  return financialRequest<BulkIssuanceJob>(tenantId, `billing/bulk-issuance-jobs/${jobId}`);
}

export function createBulkIssuanceJob(
  tenantId: string,
  input: { tariffPlanId: string; billingPeriodId: string; pageSize?: number; maxConnections?: number; asyncJob?: boolean },
) {
  return financialRequest<BulkIssuanceJob>(tenantId, "billing/bulk-issuance-jobs", {
    method: "POST", body: { asyncJob: true, ...input },
  });
}

export function bulkIssueInvoices(tenantId: string, body: BulkIssueInput) {
  return financialRequest<BulkIssueReport>(tenantId, "billing/invoices/bulk-issue", { method: "POST", body });
}

export type BulkIssuanceJobResult = {
  id: string;
  serviceConnectionId: string;
  resultStatus: string;
  resultReason: string | null;
  invoiceId: string | null;
  invoiceNumber: string | null;
  connectionNumber?: string | null;
};

export function listBulkIssuanceJobResults(tenantId: string, jobId: string, page = 0, size = 50) {
  const params = pageParams({ page, size });
  return financialRequest<FinancialPage<BulkIssuanceJobResult>>(
    tenantId, `billing/bulk-issuance-jobs/${encodeURIComponent(jobId)}/results?${params}`,
  );
}
