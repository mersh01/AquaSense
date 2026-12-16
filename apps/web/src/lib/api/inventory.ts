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

export type InventoryItem = {
  id: string;
  itemCode: string;
  name: string;
  category: string;
  unitOfMeasure: string;
  tracksSerial: boolean;
  minimumStock: string | null;
  status: string;
};

export type StockLocation = {
  id: string;
  organizationUnitId: string;
  name: string;
  code: string;
  status: string;
};

export type SerialUnit = {
  id: string;
  inventoryItemId: string;
  serialNumber: string;
  stockLocationId: string | null;
  status: string;
  deviceId: string | null;
};

type Paged<T> = {
  content: T[];
  totalElements: number;
};

export async function listInventoryItems(
  tenantId: string,
  page = 0,
  size = 20,
  q?: string,
): Promise<Paged<InventoryItem>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (q?.trim()) {
    params.set("q", q.trim());
  }
  const response = await tenantFetch(tenantId, `inventory/items?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load inventory items (${response.status})`);
  }
  return response.json() as Promise<Paged<InventoryItem>>;
}

export async function listSerialUnits(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<SerialUnit>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `inventory/serials?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load serial units (${response.status})`);
  }
  return response.json() as Promise<Paged<SerialUnit>>;
}

export async function listStockBalances(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string }>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `inventory/balances?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load balances (${response.status})`);
  }
  return response.json() as Promise<
    Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string }>
  >;
}