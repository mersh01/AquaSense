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

export type SupportTicket = {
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

export type SupportTicketStatusHistoryEntry = {
  id: string;
  fromStatus: string | null;
  toStatus: string;
  changedBy: string | null;
  changedAt: string;
  notes: string | null;
};

type Paged<T> = { content: T[] };

export async function listSupportSlaOverdue(tenantId: string): Promise<SupportTicket[]> {
  const response = await tenantFetch(tenantId, "support/tickets/sla/overdue");
  if (!response.ok) {
    throw new Error(`Failed to load SLA overdue tickets (${response.status})`);
  }
  return response.json() as Promise<SupportTicket[]>;
}

export async function listSupportTickets(tenantId: string): Promise<Paged<SupportTicket>> {
  const response = await tenantFetch(tenantId, "support/tickets");
  if (!response.ok) {
    throw new Error(`Failed to list support tickets (${response.status})`);
  }
  return response.json() as Promise<Paged<SupportTicket>>;
}

export async function createSupportTicket(
  tenantId: string,
  body: {
    customerId: string;
    serviceConnectionId?: string;
    category: string;
    subject: string;
    description: string;
    priority: string;
  },
): Promise<SupportTicket> {
  const response = await tenantFetch(tenantId, "support/tickets", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to create support ticket (${response.status})`);
  }
  return response.json() as Promise<SupportTicket>;
}

export async function getSupportTicket(tenantId: string, ticketId: string): Promise<SupportTicket> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}`);
  if (!response.ok) {
    throw new Error(`Failed to load support ticket (${response.status})`);
  }
  return response.json() as Promise<SupportTicket>;
}

export async function listSupportTicketStatusHistory(
  tenantId: string,
  ticketId: string,
): Promise<SupportTicketStatusHistoryEntry[]> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/status-history`);
  if (!response.ok) {
    throw new Error(`Failed to load status history (${response.status})`);
  }
  return response.json() as Promise<SupportTicketStatusHistoryEntry[]>;
}

export async function updateSupportTicketStatus(
  tenantId: string,
  ticketId: string,
  status: string,
  notes?: string,
): Promise<SupportTicket> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/status`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ status, notes: notes?.trim() || undefined }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update ticket status (${response.status})`);
  }
  return response.json() as Promise<SupportTicket>;
}

export type SupportTicketLink = {
  id: string;
  linkType: string;
  linkedEntityId: string | null;
  targetAccessible: boolean;
  displayLabel: string | null;
  createdAt: string;
};

export async function listSupportTicketLinks(
  tenantId: string,
  ticketId: string,
): Promise<SupportTicketLink[]> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/links`);
  if (!response.ok) {
    throw new Error(`Failed to list ticket links (${response.status})`);
  }
  return response.json() as Promise<SupportTicketLink[]>;
}

export async function addSupportTicketLink(
  tenantId: string,
  ticketId: string,
  linkType: string,
  linkedEntityId: string,
): Promise<SupportTicketLink> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/links`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ linkType, linkedEntityId }),
  });
  if (!response.ok) {
    throw new Error(`Failed to add ticket link (${response.status})`);
  }
  return response.json() as Promise<SupportTicketLink>;
}

export async function escalateSupportTicketPriority(
  tenantId: string,
  ticketId: string,
  priority: string,
  notes?: string,
): Promise<SupportTicket> {
  const response = await tenantFetch(tenantId, `support/tickets/${ticketId}/priority`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ priority, notes: notes?.trim() || undefined }),
  });
  if (!response.ok) {
    throw new Error(`Failed to escalate priority (${response.status})`);
  }
  return response.json() as Promise<SupportTicket>;
}