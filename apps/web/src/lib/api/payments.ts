import { financialRequest, pageParams, type FinancialPage } from "./financial";
import { tenantRequest } from "./http";

export type PaymentAllocation = {
  id: string;
  invoiceId: string;
  allocatedAmount: string;
  createdAt: string;
  invoiceNumber?: string | null;
};

export type PaymentRefundAllocation = {
  invoiceId: string;
  reversedAmount: string;
  invoiceNumber?: string | null;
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

export type PaymentDetail = PaymentSummary & {
  verifiedAt: string | null;
  recordedByUserId: string;
  allocations: PaymentAllocation[];
  refunds: PaymentRefund[];
};

export type PagedPayments = FinancialPage<PaymentSummary>;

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

export type PagedLedgerEntries = FinancialPage<LedgerEntry>;

export type LedgerReconciliation = {
  asOfDate: string;
  currencyCode: string;
  ledgerNetReceivable: string;
  agingOutstanding: string;
  difference: string;
};

export type StatementLine = {
  providerReference: string;
  amount: string;
  transactionAt: string;
  currencyCode?: string;
};

export type StatementInput = {
  provider: string;
  statementReference: string;
  periodFrom: string;
  periodTo: string;
  lines: StatementLine[];
};

export type StatementBatch = Omit<StatementInput, "lines"> & {
  id: string;
  status: string;
  matchedCount: number;
  discrepancyCount: number;
  unmatchedInternalCount: number;
  lines: (StatementLine & { matchStatus: string; discrepancyType: string | null })[];
  unmatchedInternalPayments: { paymentId: string; providerReference: string; amount: string; currencyCode: string }[];
};

export function importPaymentStatement(tenantId: string, body: StatementInput) {
  return financialRequest<StatementBatch>(tenantId, "payments/reconciliation/statements", { method: "POST", body });
}

export function matchPaymentStatementBatch(tenantId: string, batchId: string) {
  return financialRequest<StatementBatch>(tenantId, `payments/reconciliation/batches/${batchId}/match`, { method: "POST" });
}

export function reconcilePayment(tenantId: string, paymentId: string, body: { reconciliationReference: string; notes?: string }) {
  return financialRequest<{ reconciliationReference: string; status: string }>(
    tenantId, `payments/${paymentId}/reconcile`, { method: "POST", body },
  );
}

function query(options?: Record<string, string | undefined>) {
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(options ?? {})) {
    if (value) params.set(key, value);
  }
  return params.size ? `?${params}` : "";
}

export async function downloadLedgerExport(tenantId: string, options?: { customerId?: string }) {
  const csv = await tenantRequest<string>(tenantId, `payments/ledger/export${query(options)}`, {
    headers: { Accept: "text/csv" },
  });
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = "financial-ledger.csv";
  anchor.click();
  URL.revokeObjectURL(url);
}

type PageOptions = { page?: number; size?: number; customerId?: string };
type AgingOptions = { customerId?: string; asOfDate?: string };

export function listLedgerEntries(tenantId: string, options?: PageOptions) {
  const params = pageParams({ size: 10, ...options });
  return financialRequest<PagedLedgerEntries>(tenantId, `payments/ledger?${params}`);
}

export function getLedgerReconciliation(tenantId: string, options?: AgingOptions) {
  return financialRequest<LedgerReconciliation>(tenantId, `payments/ledger/reconciliation${query(options)}`);
}

export function getCollectionSummary(
  tenantId: string, options?: { fromDate?: string; toDate?: string; customerId?: string; organizationUnitId?: string },
) {
  return financialRequest<CollectionSummary>(tenantId, `payments/collections/summary${query(options)}`);
}

export function getReceivablesAging(tenantId: string, options?: AgingOptions & { organizationUnitId?: string }) {
  return financialRequest<ReceivablesAging>(tenantId, `payments/receivables/aging${query(options)}`);
}

export type OrganizationAgingBreakdown = {
  parentOrganizationUnitId: string;
  rows: { organizationUnitId: string; aging: ReceivablesAging }[];
};

export function getOrganizationAgingBreakdown(tenantId: string, parentOrganizationUnitId: string, options?: AgingOptions) {
  const params = query({ parentOrganizationUnitId, ...options });
  return financialRequest<OrganizationAgingBreakdown>(tenantId, `payments/receivables/aging/organization-breakdown${params}`);
}

export function listPayments(tenantId: string, options?: PageOptions) {
  return financialRequest<PagedPayments>(tenantId, `payments?${pageParams(options)}`);
}

export function getPayment(tenantId: string, paymentId: string) {
  return financialRequest<PaymentDetail>(tenantId, `payments/${encodeURIComponent(paymentId)}`);
}

export function allocatePayment(tenantId: string, paymentId: string, body: { invoiceId: string; allocatedAmount: string }) {
  return financialRequest<PaymentDetail>(tenantId, `payments/${paymentId}/allocations`, { method: "POST", body });
}

export function refundPayment(
  tenantId: string, paymentId: string,
  body: { amount: string; reason: string; idempotencyKey: string; allocations: PaymentRefundAllocation[] },
) {
  return financialRequest<PaymentDetail>(tenantId, `payments/${paymentId}/refunds`, { method: "POST", body });
}

export function approvePaymentRefund(tenantId: string, paymentId: string, refundId: string) {
  return financialRequest<PaymentDetail>(tenantId, `payments/${paymentId}/refunds/${refundId}/approve`, { method: "POST" });
}

export function rejectPaymentRefund(tenantId: string, paymentId: string, refundId: string, reason: string) {
  return financialRequest<PaymentRefund>(tenantId, `payments/${paymentId}/refunds/${refundId}/reject`, {
    method: "POST", body: { reason },
  });
}

export function recordManualPayment(
  tenantId: string,
  body: {
    customerId: string;
    amount: string;
    currencyCode?: string;
    providerReference: string;
    idempotencyKey: string;
    allocations: { invoiceId: string; allocatedAmount: string }[];
  },
) {
  return financialRequest<PaymentDetail>(tenantId, "payments/manual", { method: "POST", body });
}
