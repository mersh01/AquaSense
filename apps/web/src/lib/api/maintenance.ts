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

export type MaintenanceRequest = {
  id: string;
  deviceId: string | null;
  serviceConnectionId: string | null;
  reportedBy: string | null;
  issueType: string;
  description: string;
  priority: string;
  status: string;
  createdAt: string;
  updatedAt: string;
};

export type WorkOrder = {
  id: string;
  maintenanceRequestId: string;
  assignedTo: string | null;
  organizationUnitId: string | null;
  status: string;
  scheduledAt: string | null;
  completedAt: string | null;
  notes: string | null;
  siteLatitude: number | null;
  siteLongitude: number | null;
  siteLocationSource: string | null;
  siteLocationAccuracyMeters: number | null;
  createdAt: string;
  updatedAt: string;
};

export type WorkOrderStatusHistoryEntry = {
  id: string;
  fromStatus: string | null;
  toStatus: string;
  changedBy: string | null;
  changedAt: string;
  notes: string | null;
};

type Paged<T> = {
  content: T[];
  totalElements: number;
};

export async function createMaintenanceRequest(
  tenantId: string,
  body: {
    serviceConnectionId?: string;
    deviceId?: string;
    organizationUnitId?: string;
    issueType: string;
    description: string;
    priority?: string;
  },
): Promise<MaintenanceRequest> {
  const response = await tenantFetch(tenantId, "maintenance/requests", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to create maintenance request (${response.status})`);
  }
  return response.json() as Promise<MaintenanceRequest>;
}

export async function listMaintenanceRequests(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<MaintenanceRequest>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `maintenance/requests?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load maintenance requests (${response.status})`);
  }
  return response.json() as Promise<Paged<MaintenanceRequest>>;
}

export async function createWorkOrder(
  tenantId: string,
  body: {
    maintenanceRequestId: string;
    organizationUnitId?: string;
    assignedTo?: string;
    scheduledAt?: string;
    notes?: string;
  },
): Promise<WorkOrder> {
  const response = await tenantFetch(tenantId, "maintenance/work-orders", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to create work order (${response.status})`);
  }
  return response.json() as Promise<WorkOrder>;
}

export async function listWorkOrders(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<WorkOrder>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `maintenance/work-orders?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load work orders (${response.status})`);
  }
  return response.json() as Promise<Paged<WorkOrder>>;
}

export async function getWorkOrder(tenantId: string, workOrderId: string): Promise<WorkOrder> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}`);
  if (!response.ok) {
    throw new Error(`Failed to load work order (${response.status})`);
  }
  return response.json() as Promise<WorkOrder>;
}

export async function updateWorkOrderSiteLocation(
  tenantId: string,
  workOrderId: string,
  payload: {
    latitude: number;
    longitude: number;
    locationSource?: string;
    accuracyMeters?: number;
  },
): Promise<WorkOrder> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}/site-location`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      latitude: payload.latitude,
      longitude: payload.longitude,
      locationSource: payload.locationSource,
      accuracyMeters: payload.accuracyMeters,
    }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update site location (${response.status})`);
  }
  return response.json() as Promise<WorkOrder>;
}

export async function listWorkOrderStatusHistory(
  tenantId: string,
  workOrderId: string,
): Promise<WorkOrderStatusHistoryEntry[]> {
  const response = await tenantFetch(
    tenantId,
    `maintenance/work-orders/${workOrderId}/status-history`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load status history (${response.status})`);
  }
  return response.json() as Promise<WorkOrderStatusHistoryEntry[]>;
}

export type AssignableTechnician = {
  userId: string;
  fullName: string | null;
  email: string | null;
  openWorkOrderCount: number;
};

export async function listAssignableTechnicians(
  tenantId: string,
  organizationUnitId: string,
): Promise<AssignableTechnician[]> {
  const params = new URLSearchParams({ organizationUnitId });
  const response = await tenantFetch(
    tenantId,
    `maintenance/work-orders/assignable-technicians?${params.toString()}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load assignable technicians (${response.status})`);
  }
  return response.json() as Promise<AssignableTechnician[]>;
}

export type WorkOrderEvidence = {
  id: string;
  workOrderId: string;
  inspectionNotes: string | null;
  installationDetails: string | null;
  recordedBy: string;
  recordedAt: string;
  photos: { id: string; storageUri: string; caption: string | null }[];
  partsUsed: {
    id: string;
    inventoryItemId: string;
    stockLocationId: string;
    quantity: string;
    stockMovementId: string | null;
    notes: string | null;
  }[];
};

export async function listWorkOrderEvidence(
  tenantId: string,
  workOrderId: string,
): Promise<WorkOrderEvidence[]> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}/evidence`);
  if (!response.ok) {
    throw new Error(`Failed to load work order evidence (${response.status})`);
  }
  return response.json() as Promise<WorkOrderEvidence[]>;
}

export async function recordWorkOrderEvidence(
  tenantId: string,
  workOrderId: string,
  body: {
    inspectionNotes?: string;
    installationDetails?: string;
    photos?: { storageUri: string; caption?: string }[];
    partsUsed?: {
      inventoryItemId: string;
      stockLocationId: string;
      quantity: string;
      notes?: string;
    }[];
  },
): Promise<WorkOrderEvidence> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}/evidence`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to record work order evidence (${response.status})`);
  }
  return response.json() as Promise<WorkOrderEvidence>;
}

export async function assignWorkOrderTechnician(
  tenantId: string,
  workOrderId: string,
  assignedTo: string,
  notes?: string,
): Promise<WorkOrder> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}/assignment`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ assignedTo, notes: notes?.trim() || undefined }),
  });
  if (!response.ok) {
    throw new Error(`Failed to assign technician (${response.status})`);
  }
  return response.json() as Promise<WorkOrder>;
}

export async function updateWorkOrderStatus(
  tenantId: string,
  workOrderId: string,
  status: string,
  notes?: string,
): Promise<WorkOrder> {
  const response = await tenantFetch(tenantId, `maintenance/work-orders/${workOrderId}/status`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ status, notes: notes?.trim() || undefined }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update work order status (${response.status})`);
  }
  return response.json() as Promise<WorkOrder>;
}

export type PreventiveSchedule = {
  id: string;
  organizationUnitId: string;
  deviceId: string | null;
  serviceConnectionId: string | null;
  title: string;
  description: string | null;
  intervalDays: number;
  nextDueAt: string;
  lastCompletedAt: string | null;
  openWorkOrderId: string | null;
  status: string;
  createdAt: string;
};

export async function listPreventiveSchedules(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<PreventiveSchedule>> {
  const response = await tenantFetch(
    tenantId,
    `maintenance/preventive-schedules?page=${page}&size=${size}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to list preventive schedules (${response.status})`);
  }
  return response.json() as Promise<Paged<PreventiveSchedule>>;
}

export async function listPreventiveDueTasks(
  tenantId: string,
): Promise<{ asOf: string; schedules: PreventiveSchedule[] }> {
  const response = await tenantFetch(tenantId, "maintenance/preventive-schedules/due-tasks");
  if (!response.ok) {
    throw new Error(`Failed to load due preventive tasks (${response.status})`);
  }
  return response.json() as Promise<{ asOf: string; schedules: PreventiveSchedule[] }>;
}

export async function createPreventiveSchedule(
  tenantId: string,
  body: {
    serviceConnectionId?: string;
    deviceId?: string;
    title: string;
    description?: string;
    intervalDays: number;
    firstDueAt: string;
  },
): Promise<PreventiveSchedule> {
  const response = await tenantFetch(tenantId, "maintenance/preventive-schedules", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to create preventive schedule (${response.status})`);
  }
  return response.json() as Promise<PreventiveSchedule>;
}

export async function updatePreventiveScheduleStatus(
  tenantId: string,
  scheduleId: string,
  status: string,
): Promise<PreventiveSchedule> {
  const response = await tenantFetch(
    tenantId,
    `maintenance/preventive-schedules/${scheduleId}/status`,
    {
      method: "PATCH",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ status }),
    },
  );
  if (!response.ok) {
    throw new Error(`Failed to update preventive schedule (${response.status})`);
  }
  return response.json() as Promise<PreventiveSchedule>;
}

export async function generatePreventiveWorkOrder(
  tenantId: string,
  scheduleId: string,
): Promise<{ id: string; maintenanceRequestId: string; status: string }> {
  const response = await tenantFetch(
    tenantId,
    `maintenance/preventive-schedules/${scheduleId}/generate-work-order`,
    { method: "POST" },
  );
  if (!response.ok) {
    throw new Error(`Failed to generate work order (${response.status})`);
  }
  return response.json() as Promise<{ id: string; maintenanceRequestId: string; status: string }>;
}