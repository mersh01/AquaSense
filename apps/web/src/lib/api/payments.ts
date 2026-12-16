const TENANT_HEADER = "x-tenant-id";

export type PaymentAllocation = {
  id: string;
  invoiceId: string;
  allocatedAmount: string;
  createdAt: string;
};

export type PaymentRefundAllocation = {
  invoiceId: string;
  reversedAmount: string;
};

export type PaymentRefund = {
  id: string;
  amount: string;
  reason: string;
  status: string;
  requestedByUserId: string;
  requestedAt: string;
  approvedByUserId: string | null;
  approvedAt: string | null;
  rejectedByUserId: string | null;
  rejectedAt: string | null;
  rejectionReason: string | null;
  allocations: PaymentRefundAllocation[];
};

export type PaymentDetail = {
  id: string;
  customerId: string;
  provider: string;
  providerReference: string;
  amount: string;
  currencyCode: string;
  status: string;
  receivedAt: string;
  verifiedAt: string | null;
  allocatedAmount: string;
  unappliedAmount: string;
  refundedAmount: string;
  recordedByUserId: string;
  createdAt: string;
  allocations: PaymentAllocation[];
  refunds: PaymentRefund[];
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

export type PaymentSummary = {
  id: string;
  customerId: string;
  provider: string;
  providerReference: string;
  amount: string;
  currencyCode: string;
  status: string;
  receivedAt: string;
  createdAt: string;
  allocatedAmount: string;
  unappliedAmount: string;
  refundedAmount: string;
};

export type PagedPayments = {
  content: PaymentSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type ReceivablesAging = {
  asOfDate: string;
  currencyCode: string;
  openInvoiceCount: number;
  totalOutstanding: string;
  organizationUnitId?: string | null;
  buckets: {
    current: string;
    days1To30: string;
    days31To60: string;
    days61To90: string;
    daysOver90: string;
  };
};

export type CollectionSummary = {
  fromDate: string;
  toDate: string;
  currencyCode: string;
  paymentCount: number;
  totalCollected: string;
};

export type LedgerEntry = {
  id: string;
  customerId: string;
  entryType: string;
  signedAmount: string;
  currencyCode: string;
  sourceModule: string;
  sourceEntityId: string;
  referenceCode: string;
  effectiveAt: string;
  createdAt: string;
};

export type PagedLedgerEntries = {
  content: LedgerEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type LedgerReconciliation = {
  asOfDate: string;
  currencyCode: string;
  ledgerNetReceivable: string;
  agingOutstanding: string;
  difference: string;
};

export type StatementBatch = {
  id: string;
  provider: string;
  statementReference: string;
  periodFrom: string;
  periodTo: string;
  status: string;
  matchedCount: number;
  discrepancyCount: number;
  unmatchedInternalCount: number;
};

export async function importPaymentStatement(
  tenantId: string,
  body: {
    provider: string;
    statementReference: string;
    periodFrom: string;
    periodTo: string;
    lines: { providerReference: string; amount: string; transactionAt: string }[];
  },
): Promise<StatementBatch> {
  const response = await tenantFetch(tenantId, "payments/reconciliation/statements", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Statement import failed (${response.status})`);
  }
  return response.json() as Promise<StatementBatch>;
}

export async function matchPaymentStatementBatch(
  tenantId: string,
  batchId: string,
): Promise<StatementBatch> {
  const response = await tenantFetch(tenantId, `payments/reconciliation/batches/${batchId}/match`, {
    method: "POST",
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Statement match failed (${response.status})`);
  }
  return response.json() as Promise<StatementBatch>;
}

export async function downloadLedgerExport(tenantId: string, options?: { customerId?: string }): Promise<void> {
  const params = new URLSearchParams();
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  const query = params.toString();
  const response = await tenantFetch(
    tenantId,
    query ? `payments/ledger/export?${query}` : "payments/ledger/export",
  );
  if (!response.ok) {
    throw new Error(`Failed to export ledger (${response.status})`);
  }
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = "financial-ledger.csv";
  anchor.click();
  URL.revokeObjectURL(url);
}

export async function listLedgerEntries(
  tenantId: string,
  options?: { page?: number; size?: number; customerId?: string },
): Promise<PagedLedgerEntries> {
  const params = new URLSearchParams({
    page: String(options?.page ?? 0),
    size: String(options?.size ?? 10),
  });
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  const response = await tenantFetch(tenantId, `payments/ledger?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load ledger (${response.status})`);
  }
  return response.json() as Promise<PagedLedgerEntries>;
}

export async function getLedgerReconciliation(
  tenantId: string,
  options?: { customerId?: string; asOfDate?: string },
): Promise<LedgerReconciliation> {
  const params = new URLSearchParams();
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  if (options?.asOfDate) {
    params.set("asOfDate", options.asOfDate);
  }
  const query = params.toString();
  const response = await tenantFetch(
    tenantId,
    query ? `payments/ledger/reconciliation?${query}` : "payments/ledger/reconciliation",
  );
  if (!response.ok) {
    throw new Error(`Failed to load ledger reconciliation (${response.status})`);
  }
  return response.json() as Promise<LedgerReconciliation>;
}

export async function getCollectionSummary(
  tenantId: string,
  options?: { fromDate?: string; toDate?: string; customerId?: string },
): Promise<CollectionSummary> {
  const params = new URLSearchParams();
  if (options?.fromDate) {
    params.set("fromDate", options.fromDate);
  }
  if (options?.toDate) {
    params.set("toDate", options.toDate);
  }
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  const query = params.toString();
  const response = await tenantFetch(
    tenantId,
    query ? `payments/collections/summary?${query}` : "payments/collections/summary",
  );
  if (!response.ok) {
    throw new Error(`Failed to load collection summary (${response.status})`);
  }
  return response.json() as Promise<CollectionSummary>;
}

export async function getReceivablesAging(
  tenantId: string,
  options?: { customerId?: string; organizationUnitId?: string; asOfDate?: string },
): Promise<ReceivablesAging> {
  const params = new URLSearchParams();
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  if (options?.organizationUnitId) {
    params.set("organizationUnitId", options.organizationUnitId);
  }
  if (options?.asOfDate) {
    params.set("asOfDate", options.asOfDate);
  }
  const query = params.toString();
  const response = await tenantFetch(
    tenantId,
    query ? `payments/receivables/aging?${query}` : "payments/receivables/aging",
  );
  if (!response.ok) {
    throw new Error(`Failed to load receivables aging (${response.status})`);
  }
  return response.json() as Promise<ReceivablesAging>;
}

export type OrganizationAgingBreakdown = {
  parentOrganizationUnitId: string;
  rows: { organizationUnitId: string; aging: ReceivablesAging }[];
};

export async function getOrganizationAgingBreakdown(
  tenantId: string,
  parentOrganizationUnitId: string,
  options?: { customerId?: string; asOfDate?: string },
): Promise<OrganizationAgingBreakdown> {
  const params = new URLSearchParams({ parentOrganizationUnitId });
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  if (options?.asOfDate) {
    params.set("asOfDate", options.asOfDate);
  }
  const response = await tenantFetch(
    tenantId,
    `payments/receivables/aging/organization-breakdown?${params.toString()}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load organization aging breakdown (${response.status})`);
  }
  return response.json() as Promise<OrganizationAgingBreakdown>;
}

export async function listPayments(
  tenantId: string,
  options?: { page?: number; size?: number; customerId?: string },
): Promise<PagedPayments> {
  const params = new URLSearchParams({
    page: String(options?.page ?? 0),
    size: String(options?.size ?? 20),
  });
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  const response = await tenantFetch(tenantId, `payments?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load payments (${response.status})`);
  }
  return response.json() as Promise<PagedPayments>;
}

export async function getPayment(tenantId: string, paymentId: string): Promise<PaymentDetail> {
  const response = await tenantFetch(tenantId, `payments/${paymentId}`);
  if (!response.ok) {
    throw new Error(`Failed to load payment (${response.status})`);
  }
  return response.json() as Promise<PaymentDetail>;
}

export async function allocatePayment(
  tenantId: string,
  paymentId: string,
  input: { invoiceId: string; allocatedAmount: string },
): Promise<PaymentDetail> {
  const response = await tenantFetch(tenantId, `payments/${paymentId}/allocations`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Allocation failed (${response.status})`);
  }
  return response.json() as Promise<PaymentDetail>;
}

export async function refundPayment(
  tenantId: string,
  paymentId: string,
  input: {
    amount: string;
    reason: string;
    idempotencyKey?: string;
    allocations: { invoiceId: string; reversedAmount: string }[];
  },
): Promise<PaymentDetail> {
  const response = await tenantFetch(tenantId, `payments/${paymentId}/refunds`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Refund failed (${response.status})`);
  }
  return response.json() as Promise<PaymentDetail>;
}

export async function approvePaymentRefund(
  tenantId: string,
  paymentId: string,
  refundId: string,
): Promise<PaymentDetail> {
  const response = await tenantFetch(
    tenantId,
    `payments/${paymentId}/refunds/${refundId}/approve`,
    { method: "POST" },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Refund approval failed (${response.status})`);
  }
  return response.json() as Promise<PaymentDetail>;
}

export async function rejectPaymentRefund(
  tenantId: string,
  paymentId: string,
  refundId: string,
  reason: string,
): Promise<PaymentRefund> {
  const response = await tenantFetch(tenantId, `payments/${paymentId}/refunds/${refundId}/reject`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ reason }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Refund rejection failed (${response.status})`);
  }
  return response.json() as Promise<PaymentRefund>;
}

export async function recordManualPayment(
  tenantId: string,
  input: {
    customerId: string;
    amount: string;
    providerReference: string;
    idempotencyKey?: string;
    allocations: { invoiceId: string; allocatedAmount: string }[];
  },
): Promise<PaymentDetail> {
  const response = await tenantFetch(tenantId, "payments/manual", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Payment failed (${response.status})`);
  }
  return response.json() as Promise<PaymentDetail>;
}