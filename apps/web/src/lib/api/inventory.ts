import type { QueryClient } from "@tanstack/react-query";
import { financialRequest } from "./financial";
import { apiRequest, tenantRequest } from "./http";

const decimalAccept = "application/vnd.aquasense.decimal+json, application/json;q=0.9";

/** Invalidate list tables, sidebar options, and ID label lookups after inventory mutations. */
export function invalidateInventoryQueries(client: QueryClient, tenantId: string) {
  return Promise.all([
    client.invalidateQueries({ queryKey: ["inventory", tenantId] }),
    client.invalidateQueries({ queryKey: ["inventory-options", tenantId] }),
    client.invalidateQueries({ queryKey: ["inventory-labels", tenantId] }),
  ]);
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
  locationType?: string;
  holderUserId?: string | null;
};

export type SerialUnit = {
  id: string;
  inventoryItemId: string;
  serialNumber: string;
  stockLocationId: string | null;
  status: string;
  deviceId: string | null;
  deviceSerial?: string | null;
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
  return tenantRequest<InventoryItem>(tenantId, `inventory/items/${itemId}`, {
    method: "PATCH",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      ...body,
      minimumStock:
        body.minimumStock === "" || body.minimumStock == null
          ? undefined
          : Number(body.minimumStock),
    }),
  });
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
  return tenantRequest<InventoryItem>(tenantId, "inventory/items", {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      ...body,
      minimumStock:
        body.minimumStock === "" || body.minimumStock == null
          ? undefined
          : Number(body.minimumStock),
    }),
  });
}

export async function listSerialUnits(
  tenantId: string,
  page = 0,
  size = 20,
  options?: {
    q?: string;
    status?: string;
    inventoryItemId?: string;
    stockLocationId?: string;
  },
): Promise<Paged<SerialUnit>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (options?.q?.trim()) {
    params.set("q", options.q.trim());
  }
  if (options?.status) {
    params.set("status", options.status);
  }
  if (options?.inventoryItemId) {
    params.set("inventoryItemId", options.inventoryItemId);
  }
  if (options?.stockLocationId) {
    params.set("stockLocationId", options.stockLocationId);
  }
  return tenantRequest<Paged<SerialUnit>>(tenantId, `inventory/serials?${params.toString()}`);
}

export async function listLowStockBalances(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string; itemCode?: string | null; itemName?: string | null; locationName?: string | null }>> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  return financialRequest(tenantId, `inventory/balances/low-stock?${params}`);
}

export async function listStockBalances(
  tenantId: string,
  page = 0,
  size = 20,
): Promise<Paged<{ inventoryItemId: string; stockLocationId: string; quantityOnHand: string; quantityReserved?: string; itemCode?: string | null; itemName?: string | null; locationName?: string | null }>> {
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
  return tenantRequest<Paged<StockLocation>>(tenantId, `inventory/locations?${params.toString()}`);
}

export async function getStockLocation(tenantId: string, locationId: string): Promise<StockLocation> {
  return tenantRequest<StockLocation>(tenantId, `inventory/locations/${locationId}`);
}

export async function updateStockLocation(
  tenantId: string,
  locationId: string,
  body: { name?: string; status?: string },
): Promise<StockLocation> {
  return tenantRequest<StockLocation>(tenantId, `inventory/locations/${locationId}`, {
    method: "PATCH",
    body: JSON.stringify(body),
  });
}

export async function createStockLocation(
  tenantId: string,
  body: { organizationUnitId: string; name: string; code: string },
): Promise<StockLocation> {
  return tenantRequest<StockLocation>(tenantId, "inventory/locations", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export type StockMovement = {
  id: string;
  inventoryItemId: string;
  stockLocationId: string;
  itemCode?: string | null;
  itemName?: string | null;
  locationName?: string | null;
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
  return tenantRequest<SerialUnit>(tenantId, path, {
    method: "POST",
    body: JSON.stringify({ deviceId }),
  });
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
  stockLocationName?: string | null;
};

export type StockCountLine = {
  id: string;
  inventoryItemId: string;
  systemQuantityOnHand: string;
  countedQuantity: string;
  varianceQuantity: string;
  lineStatus: string;
  adjustmentMovementId: string | null;
  itemCode?: string | null;
  itemName?: string | null;
};

export async function listStockCountSessions(
  tenantId: string,
  page = 0,
  size = 10,
): Promise<Paged<StockCountSession>> {
  return tenantRequest<Paged<StockCountSession>>(
    tenantId,
    `inventory/stock-counts?page=${page}&size=${size}`,
  );
}

export async function createStockCountSession(
  tenantId: string,
  stockLocationId: string,
): Promise<StockCountSession> {
  return tenantRequest<StockCountSession>(tenantId, "inventory/stock-counts", {
    method: "POST",
    body: JSON.stringify({ stockLocationId }),
  });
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
  return tenantRequest<StockCountSession>(tenantId, `inventory/stock-counts/${sessionId}/submit`, {
    method: "POST",
  });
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
  return tenantRequest<SerialUnit>(tenantId, "inventory/serials", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export const MATERIAL_REQUEST_PURPOSES = [
  "CUSTOMER_WORK_ORDER",
  "NETWORK_PLANT",
  "INTERNAL",
  "STANDING_STOCK",
] as const;

export type MaterialRequestPurpose = (typeof MATERIAL_REQUEST_PURPOSES)[number];

export type MaterialRequestSummary = {
  id: string;
  requesterUserId: string;
  recipientUserId: string;
  sourceStockLocationId: string;
  organizationUnitId: string;
  purpose: string;
  workOrderId: string | null;
  status: string;
  rejectionReason: string | null;
  submittedAt: string;
  decidedAt: string | null;
  decidedByUserId: string | null;
  workOrderNumber?: string | null;
  itemSummary?: string | null;
};

export type MaterialRequestLine = {
  id: string;
  inventoryItemId: string;
  serialUnitId: string | null;
  requestedQuantity: string;
  approvedQuantity: string | null;
  handedOverQuantity: string | null;
  receivedQuantity: string | null;
  returnedQuantity: string | null;
  usedQuantity: string | null;
  transferredQuantity?: string | null;
  currentHolderUserId?: string | null;
};

export type MaterialRequestDetail = {
  request: MaterialRequestSummary;
  lines: MaterialRequestLine[];
};

type PagedMaterialRequests = {
  content: MaterialRequestSummary[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
};

export type OpenAssignedWorkOrder = {
  id: string;
  number: string;
  issueType: string | null;
  connectionAddress: string | null;
  status: string;
  organizationUnitId: string;
};

export async function listOpenAssignedWorkOrders(
  tenantId: string,
  organizationUnitId?: string,
): Promise<OpenAssignedWorkOrder[]> {
  const params = new URLSearchParams();
  if (organizationUnitId) {
    params.set("organizationUnitId", organizationUnitId);
  }
  const query = params.toString();
  return tenantRequest<OpenAssignedWorkOrder[]>(
    tenantId,
    `inventory/material-requests/open-work-orders${query ? `?${query}` : ""}`,
  );
}

export async function listMaterialRequests(
  tenantId: string,
  page = 0,
  size = 20,
  status?: string,
): Promise<PagedMaterialRequests> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status) {
    params.set("status", status);
  }
  return tenantRequest<PagedMaterialRequests>(tenantId, `inventory/material-requests?${params}`, {
    headers: { Accept: decimalAccept },
  });
}

export async function getMaterialRequest(
  tenantId: string,
  requestId: string,
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}`, {
    headers: { Accept: decimalAccept },
  });
}

export async function submitMaterialRequest(
  tenantId: string,
  body: {
    recipientUserId: string;
    sourceStockLocationId: string;
    organizationUnitId: string;
    purpose: MaterialRequestPurpose;
    workOrderId?: string;
    idempotencyKey?: string;
    lines: { inventoryItemId: string; serialUnitId?: string; requestedQuantity: string }[];
  },
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, "inventory/material-requests", {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      ...body,
      lines: body.lines.map((line) => ({
        ...line,
        requestedQuantity: Number(line.requestedQuantity),
      })),
    }),
  });
}

export async function approveMaterialRequest(
  tenantId: string,
  requestId: string,
  lines?: { lineId: string; approvedQuantity: string }[],
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/approve`, {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify(
      lines?.length
        ? { lines: lines.map((line) => ({ lineId: line.lineId, approvedQuantity: Number(line.approvedQuantity) })) }
        : {},
    ),
  });
}

export async function rejectMaterialRequest(
  tenantId: string,
  requestId: string,
  reason?: string,
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/reject`, {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({ reason: reason ?? "" }),
  });
}

export async function cancelMaterialRequest(
  tenantId: string,
  requestId: string,
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/cancel`, {
    method: "POST",
    headers: { Accept: decimalAccept },
  });
}

export async function handOverMaterialRequest(
  tenantId: string,
  requestId: string,
  lines: { lineId: string; handedQuantity: string }[],
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/hand-over`, {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      lines: lines.map((line) => ({ lineId: line.lineId, handedQuantity: Number(line.handedQuantity) })),
    }),
  });
}

export async function receiveMaterialRequest(
  tenantId: string,
  requestId: string,
  lines: { lineId: string; receivedQuantity: string }[],
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/receive`, {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      lines: lines.map((line) => ({ lineId: line.lineId, receivedQuantity: Number(line.receivedQuantity) })),
    }),
  });
}

export type MaterialHoldings = {
  holderUserId: string;
  custodyStockLocationId: string | null;
  quantityHoldings: {
    inventoryItemId: string;
    stockLocationId: string;
    quantityOnHand: string;
    quantityReserved: string;
  }[];
  serialHoldings: {
    serialUnitId: string;
    inventoryItemId: string;
    serialNumber: string;
    status: string;
  }[];
  awaitingReceipt: {
    materialRequestId: string;
    status: string;
    purpose: string;
    sourceStockLocationId: string;
    submittedAt: string;
  }[];
};

export type CustomerMaterial = {
  id: string;
  customerId: string;
  serviceConnectionId: string;
  inventoryItemId: string;
  serialUnitId: string | null;
  deviceId: string | null;
  quantity: string;
  workOrderId: string;
  stockMovementId: string | null;
  fieldReviewId: string | null;
  registrationSource: string;
  registeredAt: string;
  registeredByUserId: string;
  itemCode?: string | null;
  itemName?: string | null;
  serialNumber?: string | null;
  connectionNumber?: string | null;
};

export async function listCustomerMaterials(
  tenantId: string,
  page = 0,
  size = 20,
  options?: { serviceConnectionId?: string; customerId?: string },
): Promise<{ content: CustomerMaterial[]; totalElements: number }> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (options?.serviceConnectionId) params.set("serviceConnectionId", options.serviceConnectionId);
  if (options?.customerId) params.set("customerId", options.customerId);
  return tenantRequest(tenantId, `inventory/customer-materials?${params}`, {
    headers: { Accept: decimalAccept },
  });
}

export async function listMaterialHoldings(
  tenantId: string,
  holderUserId?: string,
): Promise<MaterialHoldings> {
  const params = holderUserId ? `?holderUserId=${encodeURIComponent(holderUserId)}` : "";
  return tenantRequest<MaterialHoldings>(tenantId, `inventory/material-holdings${params}`, {
    headers: { Accept: decimalAccept },
  });
}

export type MaterialEvent = {
  id: string;
  eventType: string;
  actorUserId: string;
  materialRequestId: string | null;
  inventoryItemId: string | null;
  serialUnitId: string | null;
  stockLocationId: string | null;
  quantity: string | null;
  createdAt: string;
};

export async function listMaterialRequestEvents(
  tenantId: string,
  requestId: string,
  page = 0,
  size = 50,
): Promise<{ content: MaterialEvent[]; totalElements: number }> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  return tenantRequest(tenantId, `inventory/material-requests/${requestId}/events?${params}`, {
    headers: { Accept: decimalAccept },
  });
}

export type MaterialCustodyTransferSummary = {
  id: string;
  fromUserId: string;
  toUserId: string;
  organizationUnitId: string;
  status: string;
  notes: string | null;
  rejectionReason: string | null;
  submittedAt: string;
  decidedAt: string | null;
  decidedByUserId: string | null;
};

export type MaterialCustodyTransferDetail = {
  transfer: MaterialCustodyTransferSummary;
  lines: { id: string; inventoryItemId: string; serialUnitId: string | null; quantity: string }[];
};

export async function listMaterialTransfers(
  tenantId: string,
  page = 0,
  size = 20,
  status?: string,
): Promise<{ content: MaterialCustodyTransferSummary[]; totalElements: number }> {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status) params.set("status", status);
  return tenantRequest(tenantId, `inventory/material-transfers?${params}`, {
    headers: { Accept: decimalAccept },
  });
}

export async function submitMaterialTransfer(
  tenantId: string,
  body: {
    toUserId: string;
    notes?: string;
    lines: { inventoryItemId: string; serialUnitId?: string; quantity: string }[];
  },
): Promise<MaterialCustodyTransferDetail> {
  return tenantRequest<MaterialCustodyTransferDetail>(tenantId, "inventory/material-transfers", {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      ...body,
      lines: body.lines.map((line) => ({ ...line, quantity: Number(line.quantity) })),
    }),
  });
}

export async function acceptMaterialTransfer(
  tenantId: string,
  transferId: string,
): Promise<MaterialCustodyTransferDetail> {
  return tenantRequest<MaterialCustodyTransferDetail>(
    tenantId,
    `inventory/material-transfers/${transferId}/accept`,
    { method: "POST", headers: { Accept: decimalAccept } },
  );
}

export async function rejectMaterialTransfer(
  tenantId: string,
  transferId: string,
  reason?: string,
): Promise<MaterialCustodyTransferDetail> {
  return tenantRequest<MaterialCustodyTransferDetail>(
    tenantId,
    `inventory/material-transfers/${transferId}/reject`,
    {
      method: "POST",
      headers: { Accept: decimalAccept },
      body: JSON.stringify({ reason: reason ?? "" }),
    },
  );
}

export async function cancelMaterialTransfer(
  tenantId: string,
  transferId: string,
): Promise<MaterialCustodyTransferDetail> {
  return tenantRequest<MaterialCustodyTransferDetail>(
    tenantId,
    `inventory/material-transfers/${transferId}/cancel`,
    { method: "POST", headers: { Accept: decimalAccept } },
  );
}

export async function returnMaterialHoldings(
  tenantId: string,
  body: {
    warehouseLocationId: string;
    inventoryItemId: string;
    serialUnitId?: string;
    quantity: string;
  },
): Promise<MaterialHoldings> {
  return tenantRequest<MaterialHoldings>(tenantId, "inventory/material-holdings/return", {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({ ...body, quantity: Number(body.quantity) }),
  });
}

export async function returnMaterialRequest(
  tenantId: string,
  requestId: string,
  lines: { lineId: string; returnedQuantity: string }[],
): Promise<MaterialRequestDetail> {
  return tenantRequest<MaterialRequestDetail>(tenantId, `inventory/material-requests/${requestId}/return`, {
    method: "POST",
    headers: { Accept: decimalAccept },
    body: JSON.stringify({
      lines: lines.map((line) => ({ lineId: line.lineId, returnedQuantity: Number(line.returnedQuantity) })),
    }),
  });
}