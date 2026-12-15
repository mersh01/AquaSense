const TENANT_HEADER = "x-tenant-id";

export type MeterReading = {
  id: string;
  deviceId: string;
  messageId: string;
  readingValue: number;
  readingUnit: string;
  measuredAt: string;
  receivedAt: string;
  validationStatus: string;
};

export type PagedMeterReadings = {
  content: MeterReading[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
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

export async function listMeterReadings(
  tenantId: string,
  deviceId: string,
  page = 0,
  size = 10,
): Promise<PagedMeterReadings> {
  const params = new URLSearchParams({
    deviceId,
    page: String(page),
    size: String(size),
  });
  const response = await tenantFetch(tenantId, `telemetry/readings?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load readings (${response.status})`);
  }
  return response.json() as Promise<PagedMeterReadings>;
}