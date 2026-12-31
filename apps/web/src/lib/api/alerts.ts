import { tenantFetch } from "./http";

export type OperationalAlert = {
  id: string;
  organizationUnitId: string | null;
  alertType: string;
  severity: string;
  status: string;
  dedupeKey: string | null;
  title: string;
  description: string | null;
  sourceType: string | null;
  sourceId: string | null;
  sourceLabel?: string | null;
  assignedToUserId: string | null;
  acknowledgedAt: string | null;
  escalatedAt: string | null;
  resolvedAt: string | null;
  resolutionNotes: string | null;
  occurrenceCount: number;
  firstOccurredAt: string;
  lastOccurredAt: string;
  createdAt: string;
};

export type AlertHistoryEntry = {
  id: string;
  action: string;
  fromStatus: string | null;
  toStatus: string | null;
  actorUserId: string | null;
  notes: string | null;
  createdAt: string;
};

export type PagedAlerts = {
  content: OperationalAlert[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listAlerts(
  tenantId: string,
  status?: string,
  severity?: string,
  page = 0,
  size = 20,
): Promise<PagedAlerts> {
  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if (status) params.set("status", status);
  if (severity) params.set("severity", severity);
  const qs = params.toString();
  const res = await tenantFetch(tenantId, `alerts${qs ? `?${qs}` : ""}`);
  if (!res.ok) {
    throw new Error(`Failed to load alerts (${res.status})`);
  }
  return res.json();
}

export async function raiseAlert(
  tenantId: string,
  payload: {
    alertType: string;
    severity: string;
    dedupeKey?: string;
    title: string;
    description?: string;
    deviceId?: string;
    serviceConnectionId?: string;
  },
): Promise<OperationalAlert> {
  const res = await tenantFetch(tenantId, "alerts", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) {
    throw new Error(`Failed to raise alert (${res.status})`);
  }
  return res.json();
}

export async function assignAlert(
  tenantId: string,
  alertId: string,
  assignedToUserId: string,
  notes?: string,
): Promise<OperationalAlert> {
  const res = await tenantFetch(tenantId, `alerts/${alertId}/assign`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ assignedToUserId, notes: notes?.trim() || null }),
  });
  if (!res.ok) {
    throw new Error(`Failed to assign alert (${res.status})`);
  }
  return res.json();
}

export async function acknowledgeAlert(
  tenantId: string,
  alertId: string,
  notes?: string,
): Promise<OperationalAlert> {
  const res = await tenantFetch(tenantId, `alerts/${alertId}/acknowledge`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ notes: notes ?? null }),
  });
  if (!res.ok) {
    throw new Error(`Failed to acknowledge alert (${res.status})`);
  }
  return res.json();
}

export async function escalateAlert(
  tenantId: string,
  alertId: string,
  notes?: string,
): Promise<OperationalAlert> {
  const res = await tenantFetch(tenantId, `alerts/${alertId}/escalate`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ notes: notes ?? null }),
  });
  if (!res.ok) {
    throw new Error(`Failed to escalate alert (${res.status})`);
  }
  return res.json();
}

export async function resolveAlert(
  tenantId: string,
  alertId: string,
  resolutionNotes: string,
): Promise<OperationalAlert> {
  const res = await tenantFetch(tenantId, `alerts/${alertId}/resolve`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ resolutionNotes }),
  });
  if (!res.ok) {
    throw new Error(`Failed to resolve alert (${res.status})`);
  }
  return res.json();
}

export async function getAlertHistory(
  tenantId: string,
  alertId: string,
): Promise<AlertHistoryEntry[]> {
  const res = await tenantFetch(tenantId, `alerts/${alertId}/history`);
  if (!res.ok) {
    throw new Error(`Failed to load alert history (${res.status})`);
  }
  return res.json();
}
