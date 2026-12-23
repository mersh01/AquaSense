import { tenantFetch } from "./http";

export type MeterReading = {
  id: string;
  deviceId: string;
  messageId: string;
  readingValue: number;
  readingUnit: string;
  measuredAt: string;
  receivedAt: string;
  validationStatus: string;
  ingestionChannel?: string;
  payloadSha256?: string | null;
};

export type IngestionFailure = {
  id: string;
  deviceId: string | null;
  externalDeviceId: string;
  messageId: string | null;
  failureCode: string;
  failureDetail: string;
  receivedAt: string;
  replayStatus?: string | null;
  replayedAt?: string | null;
  replayReadingId?: string | null;
  discardedAt?: string | null;
  quarantinePayload?: Record<string, unknown> | null;
};

export type PagedIngestionFailures = {
  content: IngestionFailure[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type TelemetryIngestionSummary = {
  deviceId: string;
  acceptedReadingCount: number;
  failureCountLast24Hours: number;
  totalFailureCount: number;
  lastReadingReceivedAt: string | null;
  lastMeasuredAt: string | null;
  latestIngestLagSeconds: number | null;
  lastFailureAt: string | null;
  lastSeenAt?: string | null;
  secondsSinceLastCommunication?: number | null;
  offlineThresholdHours?: number;
  communicationStatus?: "ONLINE" | "OFFLINE" | "NEVER_SEEN";
};

export type PagedMeterReadings = {
  content: MeterReading[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listMeterReadings(
  tenantId: string,
  scope: { deviceId: string } | { serviceConnectionId: string },
  page = 0,
  size = 10,
): Promise<PagedMeterReadings> {
  const params = new URLSearchParams({
    page: String(page),
    size: String(size),
  });
  if ("deviceId" in scope) {
    params.set("deviceId", scope.deviceId);
  } else {
    params.set("serviceConnectionId", scope.serviceConnectionId);
  }
  const response = await tenantFetch(tenantId, `telemetry/readings?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load readings (${response.status})`);
  }
  return response.json() as Promise<PagedMeterReadings>;
}

export async function getConsumptionTotals(
  tenantId: string,
  scope: { deviceId: string } | { serviceConnectionId: string },
  measuredFrom: string,
  measuredTo: string,
): Promise<{
  billableConsumption: number;
  unit: string | null;
  anomalyIntervalCount: number;
}> {
  const params = new URLSearchParams({ measuredFrom, measuredTo });
  if ("deviceId" in scope) {
    params.set("deviceId", scope.deviceId);
  } else {
    params.set("serviceConnectionId", scope.serviceConnectionId);
  }
  const response = await tenantFetch(tenantId, `telemetry/consumption-totals?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load consumption totals (${response.status})`);
  }
  return response.json() as Promise<{
    billableConsumption: number;
    unit: string | null;
    anomalyIntervalCount: number;
  }>;
}

export async function getIngestionSummary(
  tenantId: string,
  deviceId: string,
): Promise<TelemetryIngestionSummary> {
  const params = new URLSearchParams({ deviceId });
  const response = await tenantFetch(tenantId, `telemetry/ingestion-summary?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load ingestion summary (${response.status})`);
  }
  return response.json() as Promise<TelemetryIngestionSummary>;
}

export async function correctMeterReading(
  tenantId: string,
  readingId: string,
  body: { correctedValue: string; correctedUnit?: string; reason: string },
): Promise<unknown> {
  const response = await tenantFetch(tenantId, `telemetry/readings/${readingId}/correct`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to correct reading (${response.status})`);
  }
  return response.json();
}

export async function listReadingCorrections(
  tenantId: string,
  readingId: string,
): Promise<{ id: string; originalValue: number; correctedValue: number; reason: string; createdAt: string }[]> {
  const response = await tenantFetch(tenantId, `telemetry/readings/${readingId}/corrections`);
  if (!response.ok) {
    throw new Error(`Failed to load reading corrections (${response.status})`);
  }
  return response.json();
}

export async function evaluateConsumptionAnomalies(
  tenantId: string,
  deviceId: string,
): Promise<{ alertsRaised?: number; [key: string]: unknown }> {
  const params = new URLSearchParams({ deviceId });
  const response = await tenantFetch(tenantId, `telemetry/anomaly-check?${params}`, { method: "POST" });
  if (!response.ok) {
    throw new Error(`Failed to evaluate anomalies (${response.status})`);
  }
  return response.json();
}

export async function listIngestionFailures(
  tenantId: string,
  deviceId: string,
  page = 0,
  size = 10,
): Promise<PagedIngestionFailures> {
  const params = new URLSearchParams({
    deviceId,
    page: String(page),
    size: String(size),
  });
  const response = await tenantFetch(tenantId, `telemetry/ingestion-failures?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load ingestion failures (${response.status})`);
  }
  return response.json() as Promise<PagedIngestionFailures>;
}

export async function replayIngestionFailure(
  tenantId: string,
  failureId: string,
  payload: {
    externalDeviceId: string;
    messageId: string;
    readingValue: number;
    readingUnit: string;
    measuredAt: string;
    sequenceNumber?: number | null;
  },
): Promise<{ readingId: string; duplicate: boolean }> {
  const response = await tenantFetch(tenantId, `telemetry/ingestion-failures/${failureId}/replay`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    const text = await response.text().catch(() => "");
    throw new Error(`Replay failed (${response.status}) ${text}`.trim());
  }
  return response.json() as Promise<{ readingId: string; duplicate: boolean }>;
}

export async function discardIngestionFailure(
  tenantId: string,
  failureId: string,
): Promise<void> {
  const response = await tenantFetch(tenantId, `telemetry/ingestion-failures/${failureId}/discard`, {
    method: "POST",
  });
  if (!response.ok && response.status !== 204) {
    const text = await response.text().catch(() => "");
    throw new Error(`Discard failed (${response.status}) ${text}`.trim());
  }
}

export type ManualMeterReadingSubmission = {
  id: string;
  deviceId: string;
  meterReadingId: string;
  readingValue: number | null;
  readingUnit: string | null;
  measuredAt: string | null;
  validationStatus: string | null;
  evidenceStorageUri: string;
  evidenceNotes: string | null;
  approvalStatus: "APPROVED" | "PENDING" | "REJECTED";
  submittedBy: string;
  submittedAt: string;
  reviewedBy: string | null;
  reviewedAt: string | null;
  reviewNotes: string | null;
};

export type PagedManualMeterReadings = {
  content: ManualMeterReadingSubmission[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listManualReadings(
  tenantId: string,
  deviceId: string,
  page = 0,
  size = 10,
): Promise<PagedManualMeterReadings> {
  const params = new URLSearchParams({
    deviceId,
    page: String(page),
    size: String(size),
  });
  const response = await tenantFetch(tenantId, `telemetry/manual-readings?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load manual readings (${response.status})`);
  }
  return response.json() as Promise<PagedManualMeterReadings>;
}

export async function submitManualReading(
  tenantId: string,
  payload: {
    deviceId: string;
    readingValue: number;
    readingUnit: string;
    measuredAt: string;
    evidenceStorageUri: string;
    evidenceNotes?: string;
  },
): Promise<ManualMeterReadingSubmission> {
  const response = await tenantFetch(tenantId, "telemetry/manual-readings", {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    const text = await response.text().catch(() => "");
    throw new Error(`Manual reading submit failed (${response.status}) ${text}`.trim());
  }
  return response.json() as Promise<ManualMeterReadingSubmission>;
}

export async function approveManualReading(
  tenantId: string,
  submissionId: string,
  reviewNotes?: string,
): Promise<ManualMeterReadingSubmission> {
  const response = await tenantFetch(tenantId, `telemetry/manual-readings/${submissionId}/approve`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ reviewNotes: reviewNotes ?? null }),
  });
  if (!response.ok) {
    const text = await response.text().catch(() => "");
    throw new Error(`Approve failed (${response.status}) ${text}`.trim());
  }
  return response.json() as Promise<ManualMeterReadingSubmission>;
}

export async function rejectManualReading(
  tenantId: string,
  submissionId: string,
  reviewNotes: string,
): Promise<ManualMeterReadingSubmission> {
  const response = await tenantFetch(tenantId, `telemetry/manual-readings/${submissionId}/reject`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify({ reviewNotes }),
  });
  if (!response.ok) {
    const text = await response.text().catch(() => "");
    throw new Error(`Reject failed (${response.status}) ${text}`.trim());
  }
  return response.json() as Promise<ManualMeterReadingSubmission>;
}