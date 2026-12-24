import {
  approveStockCountLine,
  createInventoryItem,
  createStockCountSession,
  createStockLocation,
  getStockCountSession,
  linkSerialUnitToDevice,
  listInventoryItems,
  listLowStockBalances,
  listSerialUnits,
  listStockBalances,
  listStockCountSessions,
  listStockLocations,
  listStockMovements,
  receiveSerialUnit,
  recordStockAdjustment,
  recordStockIssue,
  recordStockReceipt,
  recordStockTransfer,
  rejectStockCountLine,
  submitStockCountSession,
  updateInventoryItem,
  updateStockLocation,
  upsertStockCountLine,
  listMaterialRequests,
  submitMaterialRequest,
  approveMaterialRequest,
} from "./inventory";
import { afterEach, expect, it, vi } from "vitest";

const TENANT = "tenant-a";

function pathOf(url: string) {
  return url.split("?")[0].replace("/api/backend/", "");
}

function header(init: RequestInit | undefined, name: string) {
  return new Headers(init?.headers).get(name);
}

function stubInventoryFetch() {
  const fetchMock = vi.fn(async (_url: string, _init?: RequestInit) =>
    Response.json({ content: [], totalElements: 0 }, {
      headers: { "Content-Type": "application/json" },
    }),
  );
  vi.stubGlobal("fetch", fetchMock);
  return fetchMock;
}

afterEach(() => vi.unstubAllGlobals());

it("lists inventory resources with tenant headers and query params", async () => {
  const fetchMock = stubInventoryFetch();
  await listInventoryItems(TENANT, 1, 50, "meter");
  await listStockLocations(TENANT, 0, 50, "main");
  await listSerialUnits(TENANT, 0, 20, { q: "SN", status: "IN_STOCK" });
  await listStockBalances(TENANT);
  await listLowStockBalances(TENANT);
  await listStockMovements(TENANT);
  await listStockCountSessions(TENANT);
  await listMaterialRequests(TENANT, 0, 20, "SUBMITTED");

  const paths = fetchMock.mock.calls.map((call) => pathOf(call[0] as string));
  expect(paths).toEqual([
    "inventory/items",
    "inventory/locations",
    "inventory/serials",
    "inventory/balances",
    "inventory/balances/low-stock",
    "inventory/movements",
    "inventory/stock-counts",
    "inventory/material-requests",
  ]);
  expect(fetchMock.mock.calls.at(-1)?.[0]).toContain("status=SUBMITTED");
  expect(fetchMock.mock.calls[0][0]).toContain("page=1");
  expect(fetchMock.mock.calls[0][0]).toContain("size=50");
  expect(fetchMock.mock.calls[0][0]).toContain("q=meter");
  expect(header(fetchMock.mock.calls[0][1], "x-tenant-id")).toBe(TENANT);
  expect(header(fetchMock.mock.calls[3][1], "accept")).toContain("application/vnd.aquasense.decimal+json");
});

it("creates and updates catalog records with JSON bodies", async () => {
  const fetchMock = stubInventoryFetch();
  await createInventoryItem(TENANT, {
    itemCode: "VLV", name: "Valve", category: "PART", unitOfMeasure: "EACH", minimumStock: "2.5",
  });
  await updateInventoryItem(TENANT, "item-1", { name: "Valve 2", status: "ACTIVE" });
  await createStockLocation(TENANT, { organizationUnitId: "org-1", name: "Main", code: "WH1" });
  await updateStockLocation(TENANT, "loc-1", { status: "INACTIVE" });

  const posts = fetchMock.mock.calls;
  expect(pathOf(posts[0][0] as string)).toBe("inventory/items");
  expect(posts[0][1]?.method).toBe("POST");
  expect(JSON.parse(String(posts[0][1]?.body))).toMatchObject({
    itemCode: "VLV", minimumStock: 2.5,
  });
  expect(pathOf(posts[1][0] as string)).toBe("inventory/items/item-1");
  expect(posts[1][1]?.method).toBe("PATCH");
  expect(pathOf(posts[2][0] as string)).toBe("inventory/locations");
  expect(pathOf(posts[3][0] as string)).toBe("inventory/locations/loc-1");
});

it("posts stock movements and serial operations with decimal-safe requests", async () => {
  const fetchMock = stubInventoryFetch();
  const base = { inventoryItemId: "item-1", stockLocationId: "loc-1", quantity: "3.25" };
  await recordStockReceipt(TENANT, { ...base, referenceNumber: "R-1" });
  await recordStockIssue(TENANT, base);
  await recordStockTransfer(TENANT, {
    ...base, fromLocationId: "loc-1", toLocationId: "loc-2",
  });
  await recordStockAdjustment(TENANT, { ...base, increase: true });
  await receiveSerialUnit(TENANT, {
    inventoryItemId: "item-1", stockLocationId: "loc-1", serialNumber: "SN-9",
  });
  await linkSerialUnitToDevice(TENANT, "serial-1", "device-1", false);

  const paths = fetchMock.mock.calls.map((call) => pathOf(call[0] as string));
  expect(paths).toContain("inventory/movements/receipt");
  expect(paths).toContain("inventory/movements/issue");
  expect(paths).toContain("inventory/movements/transfer");
  expect(paths).toContain("inventory/movements/adjustment");
  expect(paths).toContain("inventory/serials");
  expect(paths).toContain("inventory/serials/serial-1/link-device");
  const linkUrl = fetchMock.mock.calls.find((call) => pathOf(call[0] as string).includes("link-device"))?.[0] as string;
  expect(linkUrl).toContain("issue=false");
  const receiptCall = fetchMock.mock.calls.find((call) => pathOf(call[0] as string).endsWith("/receipt"));
  expect(JSON.parse(String(receiptCall?.[1]?.body)).quantity).toBe("3.25");
});

it("runs stock count session lifecycle endpoints", async () => {
  const fetchMock = stubInventoryFetch();
  await createStockCountSession(TENANT, "loc-1");
  await upsertStockCountLine(TENANT, "session-1", "item-1", "10.0000");
  await submitStockCountSession(TENANT, "session-1");
  await getStockCountSession(TENANT, "session-1");
  await approveStockCountLine(TENANT, "session-1", "line-1");
  await rejectStockCountLine(TENANT, "session-1", "line-1", "Recount");

  const paths = fetchMock.mock.calls.map((call) => pathOf(call[0] as string));
  expect(paths).toEqual([
    "inventory/stock-counts",
    "inventory/stock-counts/session-1/lines",
    "inventory/stock-counts/session-1/submit",
    "inventory/stock-counts/session-1",
    "inventory/stock-counts/session-1/lines/line-1/approve",
    "inventory/stock-counts/session-1/lines/line-1/reject",
  ]);
  const lineCall = fetchMock.mock.calls.find((call) => pathOf(call[0] as string).endsWith("/lines"));
  expect(JSON.parse(String(lineCall?.[1]?.body))).toEqual({
    inventoryItemId: "item-1", countedQuantity: "10.0000",
  });
  const approveCall = fetchMock.mock.calls.find((call) => pathOf(call[0] as string).endsWith("/approve"));
  expect(approveCall?.[1]?.body).toBeUndefined();
});

it("submits and approves material requests", async () => {
  const fetchMock = stubInventoryFetch();
  await submitMaterialRequest(TENANT, {
    recipientUserId: "user-recipient",
    sourceStockLocationId: "loc-1",
    organizationUnitId: "org-1",
    purpose: "INTERNAL",
    lines: [{ inventoryItemId: "item-1", requestedQuantity: "2" }],
  });
  await approveMaterialRequest(TENANT, "req-1");

  const paths = fetchMock.mock.calls.map((call) => pathOf(call[0] as string));
  expect(paths).toEqual(["inventory/material-requests", "inventory/material-requests/req-1/approve"]);
  const submitBody = JSON.parse(String(fetchMock.mock.calls[0][1]?.body));
  expect(submitBody.lines[0].requestedQuantity).toBe(2);
  expect(header(fetchMock.mock.calls[0][1], "x-tenant-id")).toBe(TENANT);
});