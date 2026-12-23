import { financialRequest } from "./financial";
import { apiRequest, tenantFetch } from "./http";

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
  return financialRequest(tenantId, `inventory/items?${params}`);
}

export async function updateInventoryItem(
  tenantId: string,
  itemId: string,
  body: {
    name?: string;
    category?: string;
    unitOfMeasure?: string;
    tracksSerial?: boolean;
    minimumStock?: string | number | null;
    status?: string;
  },
): Promise<InventoryItem> {
  const response = await tenantFetch(tenantId, `inventory/items/${itemId}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      ...body,
      minimumStock:
        body.minimumStock === "" || body.minimumStock == null
          ? undefined
          : Number(body.minimumStock),
    }),
  });
  if (!response.ok) {
    throw new Error(`Failed to update inventory item (${response.status})`);
  }
  return response.json() as Promise<InventoryItem>;
}

export async function createInventoryItem(
  tenantId: string,
  body: {
    itemCode: string;
    name: string;
    category: string;
    unitOfMeasure: string;
    tracksSerial?: boolean;
    minimumStock?: string | number | null;
  },
): Promise<InventoryItem> {
  const response = await tenantFetch(tenantId, "inventory/items", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      ...body,
      minimumStock:
        body.minimumStock === "" || body.minimumStock == null
          ? undefined
          : Number(body.minimumStock),
    }),
  });
  if (!response.ok) {
    throw new Error(`Failed to create inventory item (${response.status})`);
  }
  return response.json() as Promise<InventoryItem>;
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

export async function listLowStockBalances(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string }>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  return financialRequest(tenantId, `inventory/balances/low-stock?${params}`);
}

export async function listStockBalances(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string }>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  return financialRequest(tenantId, `inventory/balances?${params}`);
}

export async function listStockLocations(
  tenantId: string,
  page = 0,
  size = 50,
  q?: string,
): Promise<Paged<StockLocation>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (q?.trim()) params.set("q", q.trim());
  const response = await tenantFetch(tenantId, `inventory/locations?${params.toString()}`);
  if (!response.ok) {
    throw new Error(`Failed to load stock locations (${response.status})`);
  }
  return response.json() as Promise<Paged<StockLocation>>;
}

export async function updateStockLocation(
  tenantId: string,
  locationId: string,
  body: { name?: string; status?: string },
): Promise<StockLocation> {
  const response = await tenantFetch(tenantId, `inventory/locations/${locationId}`, {
    method: "PATCH",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to update stock location (${response.status})`);
  }
  return response.json() as Promise<StockLocation>;
}

export async function createStockLocation(
  tenantId: string,
  body: { organizationUnitId: string; name: string; code: string },
): Promise<StockLocation> {
  const response = await tenantFetch(tenantId, "inventory/locations", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    throw new Error(`Failed to create stock location (${response.status})`);
  }
  return response.json() as Promise<StockLocation>;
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
  return financialRequest(tenantId, `inventory/movements?${params}`);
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
  return financialRequest(tenantId, "inventory/movements/receipt", { method: "POST", body });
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
  return financialRequest(tenantId, "inventory/movements/issue", { method: "POST", body });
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
  return financialRequest(tenantId, "inventory/movements/transfer", { method: "POST", body });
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
  return financialRequest(tenantId, "inventory/movements/adjustment", { method: "POST", body });
}

export async function linkSerialUnitToDevice(
  tenantId: string,
  serialUnitId: string,
  deviceId: string,
  issue = true,
): Promise<SerialUnit> {
  const path = `inventory/serials/${serialUnitId}/link-device${issue ? "" : "?issue=false"}`;
  const response = await tenantFetch(tenantId, path, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ deviceId }),
  });
  if (!response.ok) {
    throw new Error(`Serial link failed (${response.status})`);
  }
  return response.json() as Promise<SerialUnit>;
}

/** Stock count creators are application user IDs, not identity-provider subjects. */
export async function currentReviewerId(): Promise<string> {
  const profile = await apiRequest<{ id: string }>("users/me");
  return profile.id;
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
  return financialRequest(tenantId, `inventory/stock-counts/${sessionId}/lines`, {
    method: "POST",
    body: { inventoryItemId, countedQuantity },
  });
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
  return financialRequest(tenantId, `inventory/stock-counts/${sessionId}/lines/${lineId}/reject`, {
    method: "POST", body: { reason },
  });
}

export async function approveStockCountLine(
  tenantId: string,
  sessionId: string,
  lineId: string,
): Promise<StockCountLine> {
  return financialRequest(tenantId, `inventory/stock-counts/${sessionId}/lines/${lineId}/approve`, {
    method: "POST",
  });
}

export async function getStockCountSession(
  tenantId: string,
  sessionId: string,
): Promise<{ session: StockCountSession; lines: StockCountLine[] }> {
  return financialRequest(tenantId, `inventory/stock-counts/${sessionId}`);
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