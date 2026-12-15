const TENANT_HEADER = "x-tenant-id";

export type PaymentAllocation = {
  id: string;
  invoiceId: string;
  allocatedAmount: string;
  createdAt: string;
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
  recordedByUserId: string;
  createdAt: string;
  allocations: PaymentAllocation[];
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