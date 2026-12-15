const TENANT_HEADER = "x-tenant-id";

export type DeviceModel = {
  id: string;
  manufacturer: string;
  modelName: string;
  hardwareVersion: string | null;
  protocol: string;
};

export type Device = {
  id: string;
  deviceModelId: string;
  serialNumber: string;
  externalDeviceId: string;
  status: string;
  firmwareVersion: string | null;
};

export type PagedDevices = {
  content: Device[];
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

export async function listDeviceModels(tenantId: string): Promise<DeviceModel[]> {
  const response = await tenantFetch(tenantId, "device-models");
  if (!response.ok) {
    throw new Error(`Failed to load device models (${response.status})`);
  }
  return response.json() as Promise<DeviceModel[]>;
}

export async function listDevices(tenantId: string): Promise<PagedDevices> {
  const response = await tenantFetch(tenantId, "devices?page=0&size=50");
  if (!response.ok) {
    throw new Error(`Failed to load devices (${response.status})`);
  }
  return response.json() as Promise<PagedDevices>;
}

export type RegisterDeviceInput = {
  deviceModelId: string;
  serialNumber: string;
  externalDeviceId: string;
  firmwareVersion?: string;
};

export async function registerDevice(
  tenantId: string,
  input: RegisterDeviceInput,
): Promise<Device> {
  const response = await tenantFetch(tenantId, "devices", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(input),
  });
  if (!response.ok) {
    throw new Error(`Failed to register device (${response.status})`);
  }
  return response.json() as Promise<Device>;
}