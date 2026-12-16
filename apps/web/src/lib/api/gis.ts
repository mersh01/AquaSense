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

export type GeographicAsset = {
  id: string;
  organizationUnitId: string;
  assetType: string;
  name: string;
  geometryType: string;
  latitude: number | null;
  longitude: number | null;
  geometryGeojson: Record<string, unknown> | null;
  locationSource: string | null;
  accuracyMeters: number | null;
  metadata: Record<string, unknown> | null;
  createdAt: string;
};

export type ServiceBoundary = {
  id: string;
  organizationUnitId: string;
  name: string;
  boundaryGeojson: Record<string, unknown>;
  createdAt: string;
};

type Paged<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export async function listGeographicAssets(
  tenantId: string,
  params?: { organizationUnitId?: string; page?: number; size?: number },
): Promise<Paged<GeographicAsset>> {
  const q = new URLSearchParams();
  q.set("page", String(params?.page ?? 0));
  q.set("size", String(params?.size ?? 50));
  if (params?.organizationUnitId) q.set("organizationUnitId", params.organizationUnitId);
  const res = await tenantFetch(tenantId, `gis/assets?${q}`);
  if (!res.ok) throw new Error(`Failed to load geographic assets (${res.status})`);
  return res.json();
}

export async function createGeographicAsset(
  tenantId: string,
  payload: {
    organizationUnitId: string;
    assetType: string;
    name: string;
    geometryType: string;
    latitude?: number;
    longitude?: number;
    geometryGeojson?: Record<string, unknown>;
    locationSource?: string;
    accuracyMeters?: number;
  },
): Promise<GeographicAsset> {
  const res = await tenantFetch(tenantId, "gis/assets", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error(`Failed to create geographic asset (${res.status})`);
  return res.json();
}

export async function listServiceBoundaries(
  tenantId: string,
  params?: { organizationUnitId?: string; page?: number; size?: number },
): Promise<Paged<ServiceBoundary>> {
  const q = new URLSearchParams();
  q.set("page", String(params?.page ?? 0));
  q.set("size", String(params?.size ?? 50));
  if (params?.organizationUnitId) q.set("organizationUnitId", params.organizationUnitId);
  const res = await tenantFetch(tenantId, `gis/service-boundaries?${q}`);
  if (!res.ok) throw new Error(`Failed to load service boundaries (${res.status})`);
  return res.json();
}