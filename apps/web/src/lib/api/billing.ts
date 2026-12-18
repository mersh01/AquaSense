const TENANT_HEADER = "x-tenant-id";

export type BillingPeriod = {
  id: string;
  name: string;
  startDate: string;
  endDate: string;
  status: string;
  createdAt: string;
};

export type PagedBillingPeriods = {
  content: BillingPeriod[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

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

export type PagedTariffPlans = {
  content: TariffPlanSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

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

export type PagedInvoices = {
  content: InvoiceSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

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

export type InvoiceDetail = InvoiceSummary & {
  replacesInvoiceId: string | null;
  cancelledAt: string | null;
  cancellationReason: string | null;
  balanceDue: string;
  adjustments: InvoiceAdjustment[];
  customerId: string;
  customerAccountId: string;
  deviceId: string;
  tariffPlanId: string;
  subtotal: string;
  taxAmount: string;
  vatRatePercent: string;
  paidAmount: string;
  tariffCode: string;
  tariffName: string;
  consumptionUnit: string | null;
  billableConsumption: string;
  unitPrice: string;
  fixedCharge: string;
  measuredFrom: string;
  measuredTo: string;
  items: InvoiceItem[];
};

export type IssuanceException = {
  serviceConnectionId: string;
  customerId: string;
  customerAccountId: string;
  organizationUnitId: string;
  connectionStatus: string;
  exceptionCodes: string[];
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

export type IssueInvoiceInput = {
  tariffPlanId: string;
  billingPeriodId: string;
  serviceConnectionId: string;
  issueDate?: string;
  dueDate?: string;
  replacesInvoiceId?: string;
};

async function tenantFetch(
  tenantId: string,
  path: string,
  init?: RequestInit,
): Promise<Response> {
  const headers = new Headers(init?.headers);
  headers.set(TENANT_HEADER, tenantId);
  return fetch(`/api/backend/${path}`, { ...init, headers, cache: "no-store" });
}

export async function listBillingPeriods(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedBillingPeriods> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `billing-periods?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load billing periods (${response.status})`);
  }
  return response.json() as Promise<PagedBillingPeriods>;
}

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

export async function getTariffPlan(
  tenantId: string,
  tariffPlanId: string,
): Promise<TariffPlanDetail> {
  const response = await tenantFetch(tenantId, `tariff-plans/${tariffPlanId}`);
  if (!response.ok) {
    throw new Error(`Failed to load tariff plan (${response.status})`);
  }
  return response.json() as Promise<TariffPlanDetail>;
}

export async function listTariffPlans(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedTariffPlans> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `tariff-plans?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load tariff plans (${response.status})`);
  }
  return response.json() as Promise<PagedTariffPlans>;
}

export type TariffTierInput = {
  minimumUsage: number;
  maximumUsage?: number;
  unitPrice: number;
};

export type CreateTariffPlanInput = {
  name: string;
  code: string;
  effectiveFrom: string;
  unitPrice?: number;
  fixedCharge?: number;
  customerClass?: string;
  tiers?: TariffTierInput[];
};

export async function createTariffPlan(
  tenantId: string,
  input: CreateTariffPlanInput,
): Promise<TariffPlanSummary> {
  const response = await tenantFetch(tenantId, "tariff-plans", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      name: input.name,
      code: input.code,
      effectiveFrom: input.effectiveFrom,
      unitPrice: input.tiers?.length ? undefined : input.unitPrice,
      fixedCharge: input.fixedCharge ?? 0,
      customerClass: input.customerClass?.trim() || undefined,
      tiers: input.tiers,
    }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Failed to create tariff plan (${response.status})`);
  }
  const body = (await response.json()) as { plan: TariffPlanSummary };
  return body.plan;
}

export type CreateTariffVersionInput = {
  effectiveFrom: string;
  unitPrice?: number;
  fixedCharge?: number;
  name?: string;
  tiers?: TariffTierInput[];
};

export async function createTariffPlanVersion(
  tenantId: string,
  tariffPlanId: string,
  input: CreateTariffVersionInput,
): Promise<TariffPlanSummary> {
  const response = await tenantFetch(tenantId, `tariff-plans/${tariffPlanId}/versions`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      effectiveFrom: input.effectiveFrom,
      unitPrice: input.tiers?.length ? undefined : input.unitPrice,
      fixedCharge: input.fixedCharge ?? 0,
      name: input.name?.trim() || undefined,
      tiers: input.tiers,
    }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Failed to create tariff version (${response.status})`);
  }
  const body = (await response.json()) as { plan: TariffPlanSummary };
  return body.plan;
}

export async function listInvoices(
  tenantId: string,
  options?: { page?: number; size?: number; billingPeriodId?: string; customerId?: string },
): Promise<PagedInvoices> {
  const params = new URLSearchParams({
    page: String(options?.page ?? 0),
    size: String(options?.size ?? 20),
  });
  if (options?.billingPeriodId) {
    params.set("billingPeriodId", options.billingPeriodId);
  }
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  const response = await tenantFetch(tenantId, `billing/invoices?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load invoices (${response.status})`);
  }
  return response.json() as Promise<PagedInvoices>;
}

export async function cancelInvoice(
  tenantId: string,
  invoiceId: string,
  reason: string,
): Promise<InvoiceDetail> {
  const response = await tenantFetch(tenantId, `billing/invoices/${invoiceId}/cancel`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ reason }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Cancel invoice failed (${response.status})`);
  }
  return response.json() as Promise<InvoiceDetail>;
}

export async function createInvoiceAdjustment(
  tenantId: string,
  invoiceId: string,
  input: { adjustmentType: "CREDIT" | "DEBIT"; amount: string; reason: string },
): Promise<InvoiceAdjustment> {
  const response = await tenantFetch(tenantId, `billing/invoices/${invoiceId}/adjustments`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Adjustment failed (${response.status})`);
  }
  return response.json() as Promise<InvoiceAdjustment>;
}

export async function approveInvoiceAdjustment(
  tenantId: string,
  invoiceId: string,
  adjustmentId: string,
): Promise<InvoiceAdjustment> {
  const response = await tenantFetch(
    tenantId,
    `billing/invoices/${invoiceId}/adjustments/${adjustmentId}/approve`,
    { method: "POST" },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Approve adjustment failed (${response.status})`);
  }
  return response.json() as Promise<InvoiceAdjustment>;
}

export async function rejectInvoiceAdjustment(
  tenantId: string,
  invoiceId: string,
  adjustmentId: string,
  reason: string,
): Promise<InvoiceAdjustment> {
  const response = await tenantFetch(
    tenantId,
    `billing/invoices/${invoiceId}/adjustments/${adjustmentId}/reject`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Reject adjustment failed (${response.status})`);
  }
  return response.json() as Promise<InvoiceAdjustment>;
}

export async function getInvoice(tenantId: string, invoiceId: string): Promise<InvoiceDetail> {
  const response = await tenantFetch(tenantId, `billing/invoices/${invoiceId}`);
  if (!response.ok) {
    throw new Error(`Failed to load invoice (${response.status})`);
  }
  return response.json() as Promise<InvoiceDetail>;
}

export async function issueInvoice(
  tenantId: string,
  input: IssueInvoiceInput,
): Promise<InvoiceDetail> {
  const response = await tenantFetch(tenantId, "billing/invoices", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Issue invoice failed (${response.status})`);
  }
  return response.json() as Promise<InvoiceDetail>;
}

export type BulkIssueConnectionResult = {
  serviceConnectionId: string;
  status: string;
  reason: string | null;
  invoiceId: string | null;
  invoiceNumber: string | null;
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

export async function getBulkIssuanceJob(
  tenantId: string,
  jobId: string,
): Promise<BulkIssuanceJob> {
  const response = await tenantFetch(tenantId, `billing/bulk-issuance-jobs/${jobId}`);
  if (!response.ok) {
    throw new Error(`Failed to load bulk job (${response.status})`);
  }
  return response.json() as Promise<BulkIssuanceJob>;
}

export async function createBulkIssuanceJob(
  tenantId: string,
  input: {
    tariffPlanId: string;
    billingPeriodId: string;
    pageSize?: number;
    maxConnections?: number;
    asyncJob?: boolean;
  },
): Promise<BulkIssuanceJob> {
  const response = await tenantFetch(tenantId, "billing/bulk-issuance-jobs", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ asyncJob: true, ...input }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Bulk job failed (${response.status})`);
  }
  return response.json() as Promise<BulkIssuanceJob>;
}

export async function waitForBulkIssuanceJob(
  tenantId: string,
  jobId: string,
  options?: { timeoutMs?: number; pollMs?: number },
): Promise<BulkIssuanceJob> {
  const timeoutMs = options?.timeoutMs ?? 120_000;
  const pollMs = options?.pollMs ?? 500;
  const deadline = Date.now() + timeoutMs;
  for (;;) {
    const job = await getBulkIssuanceJob(tenantId, jobId);
    if (job.status === "COMPLETED" || job.status === "FAILED") {
      return job;
    }
    if (Date.now() >= deadline) {
      throw new Error(`Bulk job ${jobId} did not finish within ${timeoutMs}ms (last status: ${job.status})`);
    }
    await new Promise((resolve) => setTimeout(resolve, pollMs));
  }
}

export async function bulkIssueInvoices(
  tenantId: string,
  input: BulkIssueInput,
): Promise<BulkIssueReport> {
  const response = await tenantFetch(tenantId, "billing/invoices/bulk-issue", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Bulk issue failed (${response.status})`);
  }
  return response.json() as Promise<BulkIssueReport>;
}

export async function fetchIssuanceExceptions(
  tenantId: string,
  billingPeriodId: string,
  page = 0,
  size = 50,
): Promise<IssuanceExceptionReport> {
  const params = new URLSearchParams({
    billingPeriodId,
    page: String(page),
    size: String(size),
  });
  const response = await tenantFetch(tenantId, `billing/issuance-exceptions?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load issuance exceptions (${response.status})`);
  }
  return response.json() as Promise<IssuanceExceptionReport>;
}