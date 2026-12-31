import { ApiError, tenantFetch } from "./http";

export type FinancialPage<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export function pageParams({ page = 0, size = 20, customerId }: {
  page?: number;
  size?: number;
  customerId?: string;
} = {}) {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (customerId) params.set("customerId", customerId);
  return params;
}

const decimalFields = new Set([
  "amount", "allocatedAmount", "unappliedAmount", "refundedAmount", "reversedAmount",
  "signedAmount", "totalAmount", "paidAmount", "balanceDue", "subtotal", "taxAmount",
  "vatRatePercent", "quantity", "unitPrice", "fixedCharge", "minimumUsage", "maximumUsage",
  "billableConsumption", "totalOutstanding", "current", "days1To30", "days31To60",
  "days61To90", "daysOver90", "totalCollected", "ledgerNetReceivable", "agingOutstanding",
  "difference", "totalBilledAmount", "totalPaidAmount", "outstandingBilledAmount", "billedConsumption",
  "excludedAnomalyVolume", "quantityOnHand", "systemQuantityOnHand", "countedQuantity",
  "varianceQuantity", "minimumStock",
]);

// Older servers emit BigDecimal as JSON numbers. Quote only decimal fields before
// parsing, including nested rows. Match whole JSON strings so quoted user text is untouched.
export function parseFinancialJson<T>(text: string): T {
  const tokens = /("(?:[^"\\]|\\.)*")(?:(\s*:\s*)(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?))?/g;
  const exact = text.replace(tokens, (token, key: string, separator: string, value?: string) =>
    value && decimalFields.has(key.slice(1, -1)) ? `${key}${separator}"${value}"` : token,
  );
  return JSON.parse(exact) as T;
}

export async function financialRequest<T>(
  tenantId: string | null,
  path: string,
  options?: { body?: unknown; method?: "POST"; signal?: AbortSignal },
): Promise<T> {
  const response = await tenantFetch(tenantId, path, {
    headers: { Accept: "application/vnd.aquasense.decimal+json, application/json;q=0.9" },
    method: options?.method,
    body: options?.body !== undefined ? JSON.stringify(options.body) : undefined,
    signal: options?.signal,
  });
  if (!response.ok) {
    const problem = await response.json().catch(() => null);
    const detail = problem?.detail ?? problem?.error ?? problem?.title;
    throw new ApiError(response.status, `${detail || "Request failed"} (${response.status})`);
  }
  return parseFinancialJson<T>(await response.text());
}
