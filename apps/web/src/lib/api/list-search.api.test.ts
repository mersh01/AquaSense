import { listInvoices } from "./billing";
import { listConnections } from "./connections";
import { listDevices } from "./devices";
import { listServiceBoundaries } from "./gis";
import { listWorkOrders } from "./maintenance";
import { afterEach, expect, it, vi } from "vitest";

afterEach(() => vi.unstubAllGlobals());

it("sends optional q on capped list endpoints", async () => {
  const fetchMock = vi.fn(async (url: string) => {
    expect(url).toContain("/api/backend/");
    return Response.json({ content: [], totalElements: 0, totalPages: 0, page: 0, size: 50 });
  });
  vi.stubGlobal("fetch", fetchMock);
  await listConnections("tenant-a", 0, 50, { q: "SC-9" });
  await listDevices("tenant-a", 0, 50, "SN-9");
  await listInvoices("tenant-a", { size: 50, q: "INV-9" });
  await listWorkOrders("tenant-a", 0, 50, "WO-2026");
  await listServiceBoundaries("tenant-a", { size: 50, q: "North" });
  const urls = fetchMock.mock.calls.map((call) => String(call[0]));
  expect(urls[0]).toContain("q=SC-9");
  expect(urls[1]).toContain("q=SN-9");
  expect(urls[2]).toContain("q=INV-9");
  expect(urls[3]).toContain("q=WO-2026");
  expect(urls[4]).toContain("q=North");
});
