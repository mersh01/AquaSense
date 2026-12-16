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

export type PortalCustomerSummary = {
  id: string;
  customerNumber: string;
  customerType: string;
  fullName: string;
  phone: string | null;
  email: string | null;
  address: string | null;
  status: string;
};

export type PortalCustomerAccount = {
  id: string;
  customerId: string;
  accountNumber: string;
  accountType: string;
  status: string;
  openedAt: string;
  closedAt: string | null;
};

export type PortalConnection = {
  id: string;
  customerId: string;
  customerAccountId: string;
  organizationUnitId: string;
  connectionNumber: string;
  serviceType: string;
  status: string;
  serviceAddress: string | null;
  installedAt: string | null;
};

export type PortalAccountOverview = {
  customer: PortalCustomerSummary;
  accounts: PortalCustomerAccount[];
  connections: PortalConnection[];
};

export type PortalConsumptionView = {
  serviceConnectionId: string;
  deviceId: string | null;
  externalDeviceId: string | null;
  measuredFrom: string;
  measuredTo: string;
  unit: string | null;
  billableConsumption: string;
  excludedAnomalyVolume: string;
  billableIntervalCount: number;
  anomalyIntervalCount: number;
  hasActiveMeter: boolean;
};

export type PortalInvoiceSummary = {
  id: string;
  serviceConnectionId: string;
  invoiceNumber: string;
  issueDate: string;
  dueDate: string;
  subtotal: string;
  taxAmount: string;
  totalAmount: string;
  paidAmount: string;
  balanceDue: string;
  currencyCode: string;
  status: string;
  billableConsumption: string;
  consumptionUnit: string | null;
  measuredFrom: string;
  measuredTo: string;
  createdAt: string;
};

export type PortalInvoiceItem = {
  lineNumber: number;
  description: string;
  quantity: string;
  unitPrice: string;
  amount: string;
  itemType: string;
};

export type PortalInvoiceDetail = {
  id: string;
  serviceConnectionId: string;
  billingPeriodId: string;
  invoiceNumber: string;
  issueDate: string;
  dueDate: string;
  subtotal: string;
  taxAmount: string;
  vatRatePercent: string;
  totalAmount: string;
  paidAmount: string;
  balanceDue: string;
  currencyCode: string;
  status: string;
  tariffCode: string;
  tariffName: string;
  consumptionUnit: string | null;
  billableConsumption: string;
  measuredFrom: string;
  measuredTo: string;
  createdAt: string;
  items: PortalInvoiceItem[];
};

export type PagedPortalInvoices = {
  content: PortalInvoiceSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function getPortalAccount(tenantId: string): Promise<PortalAccountOverview> {
  const res = await tenantFetch(tenantId, "me/portal/account");
  if (!res.ok) {
    throw new Error(`Failed to load portal account (${res.status})`);
  }
  return res.json();
}

export async function getPortalConsumption(
  tenantId: string,
  serviceConnectionId: string,
  measuredFrom?: string,
  measuredTo?: string,
): Promise<PortalConsumptionView> {
  const params = new URLSearchParams({ serviceConnectionId });
  if (measuredFrom) params.set("measuredFrom", measuredFrom);
  if (measuredTo) params.set("measuredTo", measuredTo);
  const res = await tenantFetch(tenantId, `me/portal/consumption?${params.toString()}`);
  if (!res.ok) {
    throw new Error(`Failed to load consumption (${res.status})`);
  }
  return res.json();
}

export async function listPortalInvoices(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalInvoices> {
  const res = await tenantFetch(
    tenantId,
    `me/portal/invoices?page=${page}&size=${size}`,
  );
  if (!res.ok) {
    throw new Error(`Failed to load invoices (${res.status})`);
  }
  return res.json();
}

export async function getPortalInvoice(
  tenantId: string,
  invoiceId: string,
): Promise<PortalInvoiceDetail> {
  const res = await tenantFetch(tenantId, `me/portal/invoices/${invoiceId}`);
  if (!res.ok) {
    throw new Error(`Failed to load invoice detail (${res.status})`);
  }
  return res.json();
}

export type PortalServiceRequest = {
  id: string;
  serviceConnectionId: string;
  issueType: string;
  description: string;
  priority: string;
  status: string;
  workOrderId: string | null;
  workOrderStatus: string | null;
  workOrderScheduledAt: string | null;
  workOrderCompletedAt: string | null;
  createdAt: string;
  updatedAt: string;
};

export type PagedPortalServiceRequests = {
  content: PortalServiceRequest[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listPortalServiceRequests(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalServiceRequests> {
  const res = await tenantFetch(
    tenantId,
    `me/portal/service-requests?page=${page}&size=${size}`,
  );
  if (!res.ok) {
    throw new Error(`Failed to load service requests (${res.status})`);
  }
  return res.json();
}

export async function submitPortalServiceRequest(
  tenantId: string,
  payload: {
    serviceConnectionId: string;
    issueType: string;
    description: string;
    priority: string;
  },
): Promise<PortalServiceRequest> {
  const res = await tenantFetch(tenantId, "me/portal/service-requests", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    throw new Error(`Failed to submit service request (${res.status})`);
  }
  return res.json();
}

export type PortalSupportTicket = {
  id: string;
  ticketNumber: string;
  customerId: string;
  serviceConnectionId: string | null;
  category: string;
  subject: string;
  description: string;
  priority: string;
  status: string;
  assignedTo: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  firstRespondedAt?: string | null;
  slaResponseDueAt?: string | null;
  slaResolutionDueAt?: string | null;
  createdAt: string;
};

export type PagedPortalSupportTickets = {
  content: PortalSupportTicket[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listPortalSupportTickets(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalSupportTickets> {
  const res = await tenantFetch(tenantId, `me/support/tickets?page=${page}&size=${size}`);
  if (!res.ok) {
    throw new Error(`Failed to load support tickets (${res.status})`);
  }
  return res.json();
}

export async function getPortalSupportTicket(
  tenantId: string,
  ticketId: string,
): Promise<PortalSupportTicket> {
  const res = await tenantFetch(tenantId, `me/support/tickets/${ticketId}`);
  if (!res.ok) {
    throw new Error(`Failed to load support ticket (${res.status})`);
  }
  return res.json();
}

export async function createPortalSupportTicket(
  tenantId: string,
  payload: {
    serviceConnectionId: string;
    category: string;
    subject: string;
    description: string;
    priority: string;
  },
): Promise<PortalSupportTicket> {
  const res = await tenantFetch(tenantId, "me/support/tickets", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    throw new Error(`Failed to create support ticket (${res.status})`);
  }
  return res.json();
}
