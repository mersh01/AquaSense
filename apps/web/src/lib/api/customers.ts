const TENANT_HEADER = "x-tenant-id";

export type Customer = {
  id: string;
  customerNumber: string;
  customerType: string;
  fullName: string;
  phone: string | null;
  email: string | null;
  address: string | null;
  status: string;
};

export type PagedCustomers = {
  content: Customer[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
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

export async function listCustomers(
  tenantId: string,
  page = 0,
  size = 20,
  q?: string,
): Promise<PagedCustomers> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (q?.trim()) {
    params.set("q", q.trim());
  }
  const response = await tenantFetch(tenantId, `customers?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load customers (${response.status})`);
  }
  return response.json() as Promise<PagedCustomers>;
}

export type CreateCustomerInput = {
  customerNumber: string;
  customerType: string;
  fullName: string;
  phone?: string;
  email?: string;
  address?: string;
};

export type CustomerAccount = {
  id: string;
  customerId: string;
  accountNumber: string;
  accountType: string;
  status: string;
  billingCustomerClass: string | null;
};

export async function getCustomer(tenantId: string, customerId: string): Promise<Customer> {
  const response = await tenantFetch(tenantId, `customers/${customerId}`);
  if (!response.ok) {
    throw new Error(`Failed to load customer (${response.status})`);
  }
  return response.json() as Promise<Customer>;
}

export async function listCustomerAccounts(
  tenantId: string,
  customerId: string,
): Promise<CustomerAccount[]> {
  const response = await tenantFetch(tenantId, `customers/${customerId}/accounts`);
  if (!response.ok) {
    throw new Error(`Failed to load accounts (${response.status})`);
  }
  return response.json() as Promise<CustomerAccount[]>;
}

export type AccountOwnershipPeriod = {
  id: string;
  customerId: string;
  effectiveFrom: string;
  effectiveUntil: string | null;
  transferReason: string | null;
  transferredByUserId: string | null;
};

export async function listAccountOwnershipHistory(
  tenantId: string,
  accountId: string,
): Promise<AccountOwnershipPeriod[]> {
  const response = await tenantFetch(tenantId, `customer-accounts/${accountId}/ownership-history`);
  if (!response.ok) {
    throw new Error(`Failed to load ownership history (${response.status})`);
  }
  return response.json() as Promise<AccountOwnershipPeriod[]>;
}

export async function transferAccountOwnership(
  tenantId: string,
  customerId: string,
  accountId: string,
  input: { targetCustomerId: string; effectiveFrom: string; reason?: string },
): Promise<CustomerAccount> {
  const response = await tenantFetch(
    tenantId,
    `customers/${customerId}/accounts/${accountId}/ownership-transfers`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        targetCustomerId: input.targetCustomerId,
        effectiveFrom: input.effectiveFrom,
        reason: input.reason?.trim() || undefined,
      }),
    },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Ownership transfer failed (${response.status})`);
  }
  return response.json() as Promise<CustomerAccount>;
}

export async function updateCustomerAccountBillingClass(
  tenantId: string,
  customerId: string,
  accountId: string,
  billingCustomerClass: string,
): Promise<CustomerAccount> {
  const response = await tenantFetch(tenantId, `customers/${customerId}/accounts/${accountId}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ billingCustomerClass }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update billing class (${response.status})`);
  }
  return response.json() as Promise<CustomerAccount>;
}

export async function createCustomer(
  tenantId: string,
  input: CreateCustomerInput,
): Promise<Customer> {
  const response = await tenantFetch(tenantId, "customers", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to create customer (${response.status})`);
  }
  return response.json() as Promise<Customer>;
}

export type CustomerImportConnectionInput = {
  connectionNumber: string;
  organizationUnitId: string;
  serviceType: string;
  serviceAddress?: string;
  serviceLatitude?: number;
  serviceLongitude?: number;
  serviceLocationSource?: string;
  serviceLocationAccuracyMeters?: number;
};

export type CustomerImportRowInput = {
  customerNumber: string;
  customerType: string;
  fullName: string;
  phone?: string;
  email?: string;
  address?: string;
  connection?: CustomerImportConnectionInput;
};

export type CustomerImportResult = {
  submittedCount: number;
  successCount: number;
  errorCount: number;
  successes: Array<{
    rowIndex: number;
    customerNumber: string;
    customerId: string;
    serviceConnectionId: string | null;
  }>;
  errors: Array<{
    rowIndex: number;
    customerNumber: string | null;
    code: string;
    message: string;
  }>;
};

export async function importCustomers(
  tenantId: string,
  rows: CustomerImportRowInput[],
): Promise<CustomerImportResult> {
  const response = await tenantFetch(tenantId, "customers/import", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ rows }),
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Customer import failed (${response.status})`);
  }
  return response.json() as Promise<CustomerImportResult>;
}

export const CUSTOMER_IMPORT_CSV_TEMPLATE = `customerNumber,customerType,fullName,phone,email,address,connectionNumber,organizationUnitId,serviceType,serviceAddress,serviceLatitude,serviceLongitude
CUS-001,INDIVIDUAL,Jane Doe,+251911000000,jane@example.com,123 Main St,SC-001,00000000-0000-0000-0000-000000000000,POTABLE_WATER,Meter box 1,9.0100,38.7600
CUS-002,BUSINESS,Acme Water Co,,,456 Industrial Ave,,,,,,,
`;

export function downloadCustomerImportCsvTemplate(): void {
  const blob = new Blob([CUSTOMER_IMPORT_CSV_TEMPLATE], { type: "text/csv;charset=utf-8" });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = "aquasense-customer-import-template.csv";
  anchor.click();
  URL.revokeObjectURL(url);
}

export async function importCustomersCsv(
  tenantId: string,
  csvText: string,
): Promise<CustomerImportResult> {
  const response = await tenantFetch(tenantId, "customers/import/csv", {
    method: "POST",
    headers: { "Content-Type": "text/csv; charset=utf-8" },
    body: csvText,
  });
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Customer CSV import failed (${response.status})`);
  }
  return response.json() as Promise<CustomerImportResult>;
}