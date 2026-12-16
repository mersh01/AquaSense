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
  lastSeenAt: string | null;
  installLatitude?: number | null;
  installLongitude?: number | null;
  installLocationSource?: string | null;
  installLocationAccuracyMeters?: number | null;
};

export type DeviceCredential = {
  id: string;
  credentialType: string;
  createdAt: string;
  revokedAt: string | null;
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

export async function getDevice(tenantId: string, deviceId: string): Promise<Device> {
  const response = await tenantFetch(tenantId, `devices/${deviceId}`);
  if (!response.ok) {
    throw new Error(`Failed to load device (${response.status})`);
  }
  return response.json() as Promise<Device>;
}

export type RegisterDeviceInput = {
  deviceModelId: string;
  serialNumber: string;
  externalDeviceId: string;
  firmwareVersion?: string;
};

export type DeviceInstallation = {
  id: string;
  deviceId: string;
  serviceConnectionId: string;
  installationStatus: string;
  installedAt: string;
  notes: string | null;
};

export async function installDevice(
  tenantId: string,
  deviceId: string,
  serviceConnectionId: string,
  notes?: string,
): Promise<DeviceInstallation> {
  const response = await tenantFetch(tenantId, "device-installations", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ deviceId, serviceConnectionId, notes }),
  });
  if (!response.ok) {
    throw new Error(`Failed to install device (${response.status})`);
  }
  return response.json() as Promise<DeviceInstallation>;
}

export async function listDeviceCredentials(
  tenantId: string,
  deviceId: string,
): Promise<DeviceCredential[]> {
  const response = await tenantFetch(tenantId, `devices/${deviceId}/credentials`);
  if (!response.ok) {
    throw new Error(`Failed to load credentials (${response.status})`);
  }
  return response.json() as Promise<DeviceCredential[]>;
}

export async function provisionDeviceCredential(
  tenantId: string,
  deviceId: string,
): Promise<DeviceCredential> {
  const response = await tenantFetch(tenantId, `devices/${deviceId}/credentials`, {
    method: "POST",
  });
  if (!response.ok) {
    throw new Error(`Failed to provision credential (${response.status})`);
  }
  return response.json() as Promise<DeviceCredential>;
}

export async function revokeDeviceCredential(
  tenantId: string,
  deviceId: string,
  credentialId: string,
): Promise<DeviceCredential> {
  const response = await tenantFetch(
    tenantId,
    `devices/${deviceId}/credentials/${credentialId}/revocation`,
    { method: "POST" },
  );
  if (!response.ok) {
    throw new Error(`Failed to revoke credential (${response.status})`);
  }
  return response.json() as Promise<DeviceCredential>;
}

export async function listDeviceInstallations(
  tenantId: string,
  deviceId: string,
): Promise<DeviceInstallation[]> {
  const response = await tenantFetch(
    tenantId,
    `device-installations?deviceId=${encodeURIComponent(deviceId)}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load installations (${response.status})`);
  }
  return response.json() as Promise<DeviceInstallation[]>;
}

export async function listConnectionInstallations(
  tenantId: string,
  serviceConnectionId: string,
): Promise<DeviceInstallation[]> {
  const response = await tenantFetch(
    tenantId,
    `device-installations?serviceConnectionId=${encodeURIComponent(serviceConnectionId)}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to load installations (${response.status})`);
  }
  return response.json() as Promise<DeviceInstallation[]>;
}

export async function updateDeviceInstallLocation(
  tenantId: string,
  deviceId: string,
  payload: {
    latitude: number;
    longitude: number;
    locationSource?: string;
    accuracyMeters?: number;
  },
): Promise<Device> {
  const response = await tenantFetch(tenantId, `devices/${deviceId}/install-location`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    throw new Error(`Failed to update install location (${response.status})`);
  }
  return response.json() as Promise<Device>;
}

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