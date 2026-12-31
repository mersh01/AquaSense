import { tenantFetch } from "./http";

export type ServiceConnection = {
  id: string;
  customerId: string;
  accountId: string;
  organizationUnitId: string;
  serviceBoundaryId: string | null;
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
  connectionNumber?: string | null;
};

export type UpdateConnectionResult = {
  connection: ServiceConnection;
  pendingStatusChangeRequest: ConnectionStatusChangeRequest | null;
};

export async function listConnections(
  tenantId: string,
  page = 0,
  size = 20,
  options?: { status?: string; customerId?: string; organizationUnitId?: string; q?: string },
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
  if (options?.q?.trim()) {
    params.set("q", options.q.trim());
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
  serviceLatitude?: number;
  serviceLongitude?: number;
  serviceLocationSource?: string;
  serviceLocationAccuracyMeters?: number;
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

export async function updateConnectionDetails(
  tenantId: string,
  connectionId: string,
  input: { serviceAddress?: string; notes?: string },
): Promise<UpdateConnectionResult> {
  const response = await tenantFetch(tenantId, `service-connections/${connectionId}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to update connection (${response.status})`);
  }
  return response.json() as Promise<UpdateConnectionResult>;
}

export async function getConnectionAssignmentsAt(
  tenantId: string,
  connectionId: string,
  effectiveAt: string,
): Promise<Record<string, unknown>> {
  const params = new URLSearchParams({ effectiveAt });
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/assignments/at?${params}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load assignment snapshot (${response.status})`);
  }
  return response.json() as Promise<Record<string, unknown>>;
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

export async function rejectConnectionStatusChangeRequest(
  tenantId: string,
  connectionId: string,
  requestId: string,
  reason: string,
): Promise<ConnectionStatusChangeRequest> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/status-change-requests/${requestId}/reject`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
  );
  if (!response.ok) {
    throw new Error(`Failed to reject status change (${response.status})`);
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

export type OrganizationAssignmentPeriod = {
  id: string;
  organizationUnitId: string;
  effectiveFrom: string;
  effectiveUntil: string | null;
  assignmentReason: string | null;
  assignedByUserId: string | null;
  organizationUnitName?: string | null;
};

export type ServiceAreaAssignmentPeriod = {
  id: string;
  serviceBoundaryId: string | null;
  effectiveFrom: string;
  effectiveUntil: string | null;
  assignmentReason: string | null;
  assignedByUserId: string | null;
  serviceBoundaryName?: string | null;
};

export type AssignmentSnapshot = {
  connectionId: string;
  effectiveAt: string;
  organizationUnitId: string | null;
  serviceBoundaryId: string | null;
};

export async function listOrganizationAssignmentHistory(
  tenantId: string,
  connectionId: string,
): Promise<OrganizationAssignmentPeriod[]> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/organization-assignment-history`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load organization assignment history (${response.status})`);
  }
  return response.json() as Promise<OrganizationAssignmentPeriod[]>;
}

export async function listServiceAreaAssignmentHistory(
  tenantId: string,
  connectionId: string,
): Promise<ServiceAreaAssignmentPeriod[]> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/service-area-assignment-history`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load service area assignment history (${response.status})`);
  }
  return response.json() as Promise<ServiceAreaAssignmentPeriod[]>;
}

export async function transferConnectionOrganization(
  tenantId: string,
  connectionId: string,
  input: { targetOrganizationUnitId: string; effectiveFrom: string; reason?: string },
): Promise<ServiceConnection> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/organization-transfers`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(input),
    },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Organization transfer failed (${response.status})`);
  }
  return response.json() as Promise<ServiceConnection>;
}

export async function assignConnectionServiceArea(
  tenantId: string,
  connectionId: string,
  input: { serviceBoundaryId: string | null; effectiveFrom: string; reason?: string },
): Promise<ServiceConnection> {
  const response = await tenantFetch(
    tenantId,
    `service-connections/${connectionId}/service-area-assignments`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        serviceBoundaryId: input.serviceBoundaryId,
        effectiveFrom: input.effectiveFrom,
        reason: input.reason?.trim() || undefined,
      }),
    },
  );
  if (!response.ok) {
    const text = await response.text();
    throw new Error(text || `Service area assignment failed (${response.status})`);
  }
  return response.json() as Promise<ServiceConnection>;
}