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
  createdAt: string;
};

type Paged<T> = { content: T[] };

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