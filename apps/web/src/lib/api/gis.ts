import { tenantFetch } from "./http";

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
  organizationUnitName?: string | null;
};

type Paged<T> = {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type BoundingBox = { minLat: number; maxLat: number; minLon: number; maxLon: number };

export async function listGeographicAssets(
  tenantId: string,
  params?: { organizationUnitId?: string; page?: number; size?: number; bounds?: BoundingBox },
): Promise<Paged<GeographicAsset>> {
  const q = new URLSearchParams();
  q.set("page", String(params?.page ?? 0));
  q.set("size", String(params?.size ?? 50));
  if (params?.organizationUnitId) q.set("organizationUnitId", params.organizationUnitId);
  if (params?.bounds) {
    for (const [key, value] of Object.entries(params.bounds)) q.set(key, String(value));
  }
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

export type LocationHistoryEntry = {
  id: string;
  changedAt: string;
  changedByUserId: string | null;
  changeKind: string;
  latitude: number | null;
  longitude: number | null;
  locationSource: string | null;
  accuracyMeters: number | null;
  notes: string | null;
};

export async function listAssetLocationHistory(
  tenantId: string,
  assetId: string,
  page = 0,
  size = 20,
): Promise<Paged<LocationHistoryEntry>> {
  const q = new URLSearchParams({ page: String(page), size: String(size) });
  const res = await tenantFetch(tenantId, `gis/assets/${assetId}/location-history?${q}`);
  if (!res.ok) throw new Error(`Failed to load location history (${res.status})`);
  return res.json();
}

export async function syncDeviceToMap(tenantId: string, deviceId: string): Promise<GeographicAsset> {
  const res = await tenantFetch(tenantId, `gis/sync/devices/${deviceId}`, { method: "POST" });
  if (!res.ok) throw new Error(`Failed to sync device to map (${res.status})`);
  return res.json();
}

export async function syncServiceConnectionToMap(
  tenantId: string,
  serviceConnectionId: string,
): Promise<GeographicAsset> {
  const res = await tenantFetch(tenantId, `gis/sync/service-connections/${serviceConnectionId}`, {
    method: "POST",
  });
  if (!res.ok) throw new Error(`Failed to sync service connection to map (${res.status})`);
  return res.json();
}

export async function syncWorkOrderToMap(
  tenantId: string,
  workOrderId: string,
): Promise<GeographicAsset> {
  const res = await tenantFetch(tenantId, `gis/sync/work-orders/${workOrderId}`, { method: "POST" });
  if (!res.ok) throw new Error(`Failed to sync work order to map (${res.status})`);
  return res.json();
}

export async function updateGeographicAssetLocation(
  tenantId: string,
  assetId: string,
  payload: {
    latitude: number;
    longitude: number;
    locationSource?: string;
    accuracyMeters?: number;
    changeKind?: string;
    notes?: string;
  },
): Promise<GeographicAsset> {
  const res = await tenantFetch(tenantId, `gis/assets/${assetId}/location`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error(`Failed to update location (${res.status})`);
  return res.json();
}

export type MapFeatures = {
  minLat: number;
  maxLat: number;
  minLon: number;
  maxLon: number;
  organizationUnitId: string | null;
  includeSubtree: boolean;
  points: {
    id: string;
    organizationUnitId: string;
    assetType: string;
    name: string;
    latitude: number;
    longitude: number;
    locationSource: string | null;
    accuracyMeters: number | null;
  }[];
  clusters: {
    latitude: number;
    longitude: number;
    pointCount: number;
    assetIds: string[];
  }[];
  boundaries: {
    id: string;
    organizationUnitId: string;
    name: string;
    boundaryGeojson: Record<string, unknown>;
  }[];
};

export async function getMapFeatures(
  tenantId: string,
  params: {
    minLat: number;
    maxLat: number;
    minLon: number;
    maxLon: number;
    organizationUnitId?: string;
    includeSubtree?: boolean;
    cluster?: boolean;
    clusterCellDegrees?: number;
    assetType?: string;
  },
): Promise<MapFeatures> {
  const q = new URLSearchParams();
  q.set("minLat", String(params.minLat));
  q.set("maxLat", String(params.maxLat));
  q.set("minLon", String(params.minLon));
  q.set("maxLon", String(params.maxLon));
  if (params.organizationUnitId) q.set("organizationUnitId", params.organizationUnitId);
  if (params.includeSubtree !== undefined) q.set("includeSubtree", String(params.includeSubtree));
  if (params.cluster !== undefined) q.set("cluster", String(params.cluster));
  if (params.clusterCellDegrees !== undefined) {
    q.set("clusterCellDegrees", String(params.clusterCellDegrees));
  }
  if (params.assetType) q.set("assetType", params.assetType);
  const res = await tenantFetch(tenantId, `gis/map/features?${q}`);
  if (!res.ok) throw new Error(`Failed to load map features (${res.status})`);
  return res.json();
}

export async function createServiceBoundary(
  tenantId: string,
  payload: { organizationUnitId: string; name: string; boundaryGeojson: Record<string, unknown> },
): Promise<ServiceBoundary> {
  const res = await tenantFetch(tenantId, "gis/service-boundaries", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload),
  });
  if (!res.ok) throw new Error(`Failed to create service boundary (${res.status})`);
  return res.json();
}

export async function listServiceBoundaries(
  tenantId: string,
  params?: { organizationUnitId?: string; page?: number; size?: number; q?: string },
): Promise<Paged<ServiceBoundary>> {
  const q = new URLSearchParams();
  q.set("page", String(params?.page ?? 0));
  q.set("size", String(params?.size ?? 50));
  if (params?.organizationUnitId) q.set("organizationUnitId", params.organizationUnitId);
  if (params?.q?.trim()) q.set("q", params.q.trim());
  const res = await tenantFetch(tenantId, `gis/service-boundaries?${q}`);
  if (!res.ok) throw new Error(`Failed to load service boundaries (${res.status})`);
  return res.json();
}