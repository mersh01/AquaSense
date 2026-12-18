const TENANT_HEADER = "x-tenant-id";

export type ServiceConnection = {
  id: string;
  customerId: string;
  accountId: string;
  organizationUnitId: string;
  connectionNumber: string;
  serviceType: string;
  status: string;
  serviceAddress: string | null;
  serviceLatitude: number | null;
  serviceLongitude: number | null;
  serviceLocationSource: string | null;
  serviceLocationAccuracyMeters: number | null;
};

export type PagedConnections = {
  content: ServiceConnection[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type ConnectionStatusHistory = {
  id: string;
  fromStatus: string | null;
  toStatus: string;
  changedAt: string;
  notes: string | null;
};

export type ConnectionStatusChangeRequest = {
  id: string;
  connectionId: string;
  fromStatus: string;
  toStatus: string;
  status: string;
  notes: string | null;
  requestedAt: string;
  decidedAt: string | null;
  decisionReason: string | null;
};

export type UpdateConnectionResult = {
  connection: ServiceConnection;
  pendingStatusChangeRequest: ConnectionStatusChangeRequest | null;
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

export async function listConnections(
  tenantId: string,
  page = 0,
  size = 20,
  options?: { status?: string; customerId?: string; organizationUnitId?: string },
): Promise<PagedConnections> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (options?.status) {
    params.set("status", options.status);
  }
  if (options?.customerId) {
    params.set("customerId", options.customerId);
  }
  if (options?.organizationUnitId) {
    params.set("organizationUnitId", options.organizationUnitId);
  }
  const response = await tenantFetch(tenantId, `service-connections?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load connections (${response.status})`);
  }
  return response.json() as Promise<PagedConnections>;
}

export type CreateConnectionInput = {
  customerId: string;
  accountId: string;
  organizationUnitId: string;
  connectionNumber: string;
  serviceType: string;
  serviceAddress?: string;
};

export async function createConnection(
  tenantId: string,
  input: CreateConnectionInput,
): Promise<ServiceConnection> {
  const response = await tenantFetch(tenantId, "service-connections", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to create connection (${response.status})`);
  }
  return response.json() as Promise<ServiceConnection>;
}

export async function getConnection(
  tenantId: string,
  connectionId: string,
): Promise<ServiceConnection> {
  const response = await tenantFetch(tenantId, `service-connections/${connectionId}`);
  if (!response.ok) {
    throw new Error(`Failed to load connection (${response.status})`);
  }
  return response.json() as Promise<ServiceConnection>;
}

export async function updateConnectionServiceLocation(
  tenantId: string,
  connectionId: string,
  payload: {
    latitude: number;
    longitude: number;
    locationSource?: string;
    accuracyMeters?: number;
  },
): Promise<ServiceConnection> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/service-location`,
    {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        latitude: payload.latitude,
        longitude: payload.longitude,
        locationSource: payload.locationSource,
        accuracyMeters: payload.accuracyMeters,
      }),
    },
  );
  if (!response.ok) {
    throw new Error(`Failed to update service location (${response.status})`);
  }
  return response.json() as Promise<ServiceConnection>;
}

export async function updateConnectionStatus(
  tenantId: string,
  connectionId: string,
  status: string,
  notes?: string,
): Promise<UpdateConnectionResult> {
  const response = await tenantFetch(tenantId, `service-connections/${connectionId}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ status, notes }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update connection (${response.status})`);
  }
  return response.json() as Promise<UpdateConnectionResult>;
}

export async function listPendingConnectionStatusChangeRequests(
  tenantId: string,
): Promise<ConnectionStatusChangeRequest[]> {
  const response = await tenantFetch(tenantId, "service-connections/status-change-requests");
  if (!response.ok) {
    throw new Error(`Failed to load pending status changes (${response.status})`);
  }
  return response.json() as Promise<ConnectionStatusChangeRequest[]>;
}

export async function approveConnectionStatusChangeRequest(
  tenantId: string,
  connectionId: string,
  requestId: string,
): Promise<ConnectionStatusChangeRequest> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/status-change-requests/${requestId}/approve`,
    { method: "POST" },
  );
  if (!response.ok) {
    throw new Error(`Failed to approve status change (${response.status})`);
  }
  return response.json() as Promise<ConnectionStatusChangeRequest>;
}

export async function fetchConnectionStatusHistory(
  tenantId: string,
  connectionId: string,
): Promise<ConnectionStatusHistory[]> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/status-history`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load status history (${response.status})`);
  }
  return response.json() as Promise<ConnectionStatusHistory[]>;
}