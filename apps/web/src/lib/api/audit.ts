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

export type AuditLogEntry = {
  id: string;
  tenantId: string | null;
  actorUserId: string | null;
  action: string;
  resourceType: string;
  resourceId: string | null;
  oldValues: Record<string, unknown>;
  newValues: Record<string, unknown>;
  createdAt: string;
};

export type PagedAuditLogs = {
  content: AuditLogEntry[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listAuditLogs(
  tenantId: string,
  filters?: { action?: string; resourceType?: string; from?: string; to?: string },
  page = 0,
  size = 20,
): Promise<PagedAuditLogs> {
  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if (filters?.action) params.set("action", filters.action);
  if (filters?.resourceType) params.set("resourceType", filters.resourceType);
  if (filters?.from) params.set("from", filters.from);
  if (filters?.to) params.set("to", filters.to);
  const res = await tenantFetch(tenantId, `audit-logs?${params.toString()}`);
  if (!res.ok) {
    throw new Error(`Failed to load audit logs (${res.status})`);
  }
  return res.json();
}

export async function exportAuditLogsCsv(
  tenantId: string,
  filters?: { action?: string; resourceType?: string; from?: string; to?: string },
): Promise<string> {
  const params = new URLSearchParams();
  if (filters?.action) params.set("action", filters.action);
  if (filters?.resourceType) params.set("resourceType", filters.resourceType);
  if (filters?.from) params.set("from", filters.from);
  if (filters?.to) params.set("to", filters.to);
  const qs = params.toString();
  const res = await tenantFetch(tenantId, `audit-logs/export${qs ? `?${qs}` : ""}`);
  if (!res.ok) {
    throw new Error(`Failed to export audit logs (${res.status})`);
  }
  return res.text();
}
