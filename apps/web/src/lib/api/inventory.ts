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
  options?: { q?: string; status?: string },
): Promise<Paged<SerialUnit>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (options?.q?.trim()) {
    params.set("q", options.q.trim());
  }
  if (options?.status) {
    params.set("status", options.status);
  }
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

export async function listStockLocations(
  tenantId: string,
  page = 0,
  size = 50,
): Promise<Paged<StockLocation>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `inventory/locations?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load stock locations (${response.status})`);
  }
  return response.json() as Promise<Paged<StockLocation>>;
}

export type StockMovement = {
  id: string;
  inventoryItemId: string;
  stockLocationId: string;
  movementType: string;
  quantity: string;
  referenceNumber: string | null;
  createdAt: string;
};

export async function listStockMovements(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<StockMovement>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  const response = await tenantFetch(tenantId, `inventory/movements?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load movements (${response.status})`);
  }
  return response.json() as Promise<Paged<StockMovement>>;
}

export async function recordStockReceipt(
  tenantId: string,
  body: {
    inventoryItemId: string;
    stockLocationId: string;
    quantity: string;
    referenceNumber?: string;
    notes?: string;
  },
): Promise<StockMovement> {
  const response = await tenantFetch(tenantId, "inventory/movements/receipt", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Stock receipt failed (${response.status})`);
  }
  return response.json() as Promise<StockMovement>;
}

export async function recordStockIssue(
  tenantId: string,
  body: {
    inventoryItemId: string;
    stockLocationId: string;
    quantity: string;
    referenceNumber?: string;
    notes?: string;
  },
): Promise<StockMovement> {
  const response = await tenantFetch(tenantId, "inventory/movements/issue", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Stock issue failed (${response.status})`);
  }
  return response.json() as Promise<StockMovement>;
}

export async function recordStockTransfer(
  tenantId: string,
  body: {
    inventoryItemId: string;
    fromLocationId: string;
    toLocationId: string;
    quantity: string;
    referenceNumber?: string;
    notes?: string;
  },
): Promise<{ transferOut: StockMovement; transferIn: StockMovement }> {
  const response = await tenantFetch(tenantId, "inventory/movements/transfer", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Stock transfer failed (${response.status})`);
  }
  return response.json() as Promise<{ transferOut: StockMovement; transferIn: StockMovement }>;
}

export async function recordStockAdjustment(
  tenantId: string,
  body: {
    inventoryItemId: string;
    stockLocationId: string;
    quantity: string;
    increase: boolean;
    referenceNumber?: string;
    notes?: string;
  },
): Promise<StockMovement> {
  const response = await tenantFetch(tenantId, "inventory/movements/adjustment", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Stock adjustment failed (${response.status})`);
  }
  return response.json() as Promise<StockMovement>;
}

export async function linkSerialUnitToDevice(
  tenantId: string,
  serialUnitId: string,
  deviceId: string,
): Promise<SerialUnit> {
  const response = await tenantFetch(tenantId, `inventory/serials/${serialUnitId}/link-device`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ deviceId }),
  });
  if (!response.ok) {
    throw new Error(`Serial link failed (${response.status})`);
  }
  return response.json() as Promise<SerialUnit>;
}

export type StockCountSession = {
  id: string;
  stockLocationId: string;
  status: string;
  createdBy: string;
  submittedAt: string | null;
  createdAt: string;
};

export type StockCountLine = {
  id: string;
  inventoryItemId: string;
  systemQuantityOnHand: string;
  countedQuantity: string;
  varianceQuantity: string;
  lineStatus: string;
  adjustmentMovementId: string | null;
};

export async function listStockCountSessions(
  tenantId: string,
  page = 0,
  size = 10,
): Promise<Paged<StockCountSession>> {
  const response = await tenantFetch(
    tenantId,
    `inventory/stock-counts?page=${page}&size=${size}`,
  );
  if (!response.ok) {
    throw new Error(`Failed to list stock counts (${response.status})`);
  }
  return response.json() as Promise<Paged<StockCountSession>>;
}

export async function createStockCountSession(
  tenantId: string,
  stockLocationId: string,
): Promise<StockCountSession> {
  const response = await tenantFetch(tenantId, "inventory/stock-counts", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ stockLocationId }),
  });
  if (!response.ok) {
    throw new Error(`Failed to create stock count (${response.status})`);
  }
  return response.json() as Promise<StockCountSession>;
}

export async function upsertStockCountLine(
  tenantId: string,
  sessionId: string,
  inventoryItemId: string,
  countedQuantity: string,
): Promise<StockCountLine> {
  const response = await tenantFetch(tenantId, `inventory/stock-counts/${sessionId}/lines`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ inventoryItemId, countedQuantity }),
  });
  if (!response.ok) {
    throw new Error(`Failed to save count line (${response.status})`);
  }
  return response.json() as Promise<StockCountLine>;
}

export async function submitStockCountSession(
  tenantId: string,
  sessionId: string,
): Promise<StockCountSession> {
  const response = await tenantFetch(tenantId, `inventory/stock-counts/${sessionId}/submit`, {
    method: "POST",
  });
  if (!response.ok) {
    throw new Error(`Failed to submit stock count (${response.status})`);
  }
  return response.json() as Promise<StockCountSession>;
}

export async function rejectStockCountLine(
  tenantId: string,
  sessionId: string,
  lineId: string,
  reason: string,
): Promise<StockCountLine> {
  const response = await tenantFetch(
    tenantId,
    `inventory/stock-counts/${sessionId}/lines/${lineId}/reject`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ reason }),
    },
  );
  if (!response.ok) {
    throw new Error(`Failed to reject variance (${response.status})`);
  }
  return response.json() as Promise<StockCountLine>;
}

export async function approveStockCountLine(
  tenantId: string,
  sessionId: string,
  lineId: string,
): Promise<StockCountLine> {
  const response = await tenantFetch(
    tenantId,
    `inventory/stock-counts/${sessionId}/lines/${lineId}/approve`,
    { method: "POST" },
  );
  if (!response.ok) {
    throw new Error(`Failed to approve variance (${response.status})`);
  }
  return response.json() as Promise<StockCountLine>;
}

export async function getStockCountSession(
  tenantId: string,
  sessionId: string,
): Promise<{ session: StockCountSession; lines: StockCountLine[] }> {
  const response = await tenantFetch(tenantId, `inventory/stock-counts/${sessionId}`);
  if (!response.ok) {
    throw new Error(`Failed to load stock count (${response.status})`);
  }
  return response.json() as Promise<{ session: StockCountSession; lines: StockCountLine[] }>;
}

export async function receiveSerialUnit(
  tenantId: string,
  body: {
    inventoryItemId: string;
    stockLocationId: string;
    serialNumber: string;
    referenceNumber?: string;
  },
): Promise<SerialUnit> {
  const response = await tenantFetch(tenantId, "inventory/serials", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Serial receive failed (${response.status})`);
  }
  return response.json() as Promise<SerialUnit>;
}