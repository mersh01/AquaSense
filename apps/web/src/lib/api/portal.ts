import { tenantFetch, tenantRequest } from "@/lib/api/http";
import { financialRequest } from "./financial";
export { portalPermissions } from "@/lib/permissions";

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
  billingCustomerClass: string | null;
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

export type PortalInvoiceDetail = PortalInvoiceSummary & {
  billingPeriodId: string;
  vatRatePercent: string;
  tariffCode: string;
  tariffName: string;
  items: PortalInvoiceItem[];
};

export type PortalPage<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type PagedPortalInvoices = PortalPage<PortalInvoiceSummary>;

export async function getPortalAccount(tenantId: string): Promise<PortalAccountOverview> {
  return tenantRequest(tenantId, "me/portal/account");
}

export async function updatePortalContact(
  tenantId: string,
  body: { phone?: string; email?: string; address?: string },
): Promise<void> {
  const response = await tenantFetch(tenantId, "me/portal/account/contact", {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to update contact details (${response.status})`);
  }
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
  return financialRequest(tenantId, `me/portal/consumption?${params}`);
}

export async function listPortalInvoices(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalInvoices> {
  return financialRequest(tenantId, `me/portal/invoices?page=${page}&size=${size}`);
}

export async function getPortalInvoice(
  tenantId: string,
  invoiceId: string,
): Promise<PortalInvoiceDetail> {
  return financialRequest(tenantId, `me/portal/invoices/${encodeURIComponent(invoiceId)}`);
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

export type PagedPortalServiceRequests = PortalPage<PortalServiceRequest>;

export async function listPortalServiceRequests(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalServiceRequests> {
  return tenantRequest(tenantId, `me/portal/service-requests?page=${page}&size=${size}`);
}

export async function getPortalServiceRequest(
  tenantId: string,
  requestId: string,
): Promise<PortalServiceRequest> {
  return tenantRequest(tenantId, `me/portal/service-requests/${encodeURIComponent(requestId)}`);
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
  return tenantRequest(tenantId, "me/portal/service-requests", {
    method: "POST",
    body: JSON.stringify(payload),
  });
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

export type PagedPortalSupportTickets = PortalPage<PortalSupportTicket>;

export async function listPortalSupportTickets(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PagedPortalSupportTickets> {
  return tenantRequest(tenantId, `me/support/tickets?page=${page}&size=${size}`);
}

export async function getPortalSupportTicket(
  tenantId: string,
  ticketId: string,
): Promise<PortalSupportTicket> {
  return tenantRequest(tenantId, `me/support/tickets/${encodeURIComponent(ticketId)}`);
}

export type PortalWorkReview = {
  id: string;
  workOrderId: string;
  issueType: string;
  status: string;
  serialNumber: string | null;
  model: string | null;
  reading: string | null;
  oldReading: string | null;
  replacementReason: string | null;
  measuredAt: string | null;
  notes: string | null;
  reason: string | null;
  submittedAt: string;
  decidedAt: string | null;
  photoCount: number;
  readingStatus: string | null;
  partsUsed: {
    inventoryItemId: string;
    inventoryItemCode: string | null;
    inventoryItemName: string | null;
    quantity: string;
    notes: string | null;
  }[];
};

export async function listPortalWorkReviews(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<PortalPage<PortalWorkReview>> {
  return tenantRequest(tenantId, `me/portal/work-reviews?page=${page}&size=${size}`);
}

export async function decidePortalWorkReview(
  tenantId: string,
  reviewId: string,
  body: { approve: boolean; reason?: string },
): Promise<PortalWorkReview> {
  return tenantRequest(tenantId, `me/portal/work-reviews/${encodeURIComponent(reviewId)}/decision`, {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export async function getPortalWorkReviewPhoto(
  tenantId: string,
  reviewId: string,
  index: number,
): Promise<Blob> {
  const response = await tenantFetch(
    tenantId,
    `me/portal/work-reviews/${encodeURIComponent(reviewId)}/photos/${index}`,
  );
  if (!response.ok) throw new Error(`Could not load photo (${response.status})`);
  return response.blob();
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
  return tenantRequest(tenantId, "me/support/tickets", {
    method: "POST",
    body: JSON.stringify(payload),
  });
}
