import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import Maintenance from "./page";
import WorkOrder from "./work-orders/[id]/page";

vi.mock("next/navigation", () => ({ useParams: () => ({ id: "wo" }) }));
afterEach(() => vi.unstubAllGlobals());

function setup(detail = false, allowed = true, extras: string[] = []) {
  setDevTenantId("north");
  const calls = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    calls(url, tenantId, typeof init.body === "string" ? JSON.parse(init.body) : init.body);
    if (!allowed) return new Response(null, { status: 403 });
    if (url.endsWith("/permissions")) return Response.json({ tenantId, permissionCodes: detail
      ? [Permission.maintenanceWorkOrderRead, Permission.maintenanceWorkOrderManage, ...extras]
      : [Permission.maintenanceRequestRead] });
    if (url.includes("/requests?")) return Response.json({ content: [{ id: "r", issueType: "Leak", status: "OPEN" }], totalElements: 1 });
    if (url.endsWith("/status-history")) return Response.json([{ id: "h", notes: "Reported", toStatus: "SCHEDULED" }]);
    if (url.endsWith("/field-review")) return new Response(null, { status: 404 });
    if (url.endsWith("/evidence")) return Response.json([]);
    if (url.endsWith("/files")) return Response.json({ storageUri: "aquasense-file://north/pic", originalFilename: "pic.png" });
    if (url.includes("/inventory/items?")) return Response.json({ content: [{ id: "p", itemCode: "P", name: "Part", status: "ACTIVE", tracksSerial: false }] });
    if (url.includes("/inventory/material-holdings")) return Response.json({
      holderUserId: "t", custodyStockLocationId: "s",
      quantityHoldings: [{ inventoryItemId: "p", stockLocationId: "s", quantityOnHand: "5", quantityReserved: "0" }],
      serialHoldings: [], awaitingReceipt: [],
    });
    if (url.includes("/inventory/locations?")) return Response.json({ content: [{ id: "s", code: "S", name: "Store", status: "ACTIVE", locationType: "WAREHOUSE" }] });
    if (url.includes("/assignable-technicians?")) return Response.json([{ userId: "t", fullName: "Pat", openWorkOrderCount: 2 }]);
    return Response.json({ id: "wo", organizationUnitId: "org", status: "ASSIGNED", assignedTo: "t" });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}>{detail ? <WorkOrder /> : <Maintenance />}</QueryClientProvider>);
  return { calls, user: userEvent.setup() };
}

it("only loads permitted request data", async () => {
  const { calls } = setup();
  await screen.findByText("Leak");
  expect(screen.queryByText("Work orders")).toBeNull();
  expect(screen.queryByText("Create work order")).toBeNull();
  expect(calls).toHaveBeenCalledTimes(2);
});

it("stops at a failed permission check", async () => {
  const { calls } = setup(true, false);
  await screen.findByRole("alert");
  expect(calls).toHaveBeenCalledTimes(1);
});

it("assigns from org-scoped candidates and blocks empty evidence without granting stock or upload access", async () => {
  const { calls, user } = setup(true);
  await screen.findByText("Reported");
  await user.click(screen.getByText("Save evidence"));
  await screen.findByText("Include notes, a photo or a part.");
  expect(screen.queryByText("Upload photo")).toBeNull();
  expect(calls.mock.calls.some(([path]) => path.includes("/inventory/"))).toBe(false);
  await user.click(await screen.findByText("Choose technician"));
  await user.click(screen.getByText("Pat · 2 open"));
  await user.click(screen.getByRole("button", { name: "Assign" }));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("/api/backend/maintenance/work-orders/wo/assignment", "north", { assignedTo: "t" }));
  expect(calls).toHaveBeenCalledWith("/api/backend/maintenance/work-orders/assignable-technicians?organizationUnitId=org", "north", undefined);
});

it("includes uploaded photo and stock issue only after completing the part selection", async () => {
  const { calls, user } = setup(true, true, [
    Permission.fileUpload, Permission.inventoryItemRead, Permission.inventoryMaterialRead, Permission.inventoryMovementManage,
  ]);
  const upload = await screen.findByLabelText("Upload photo");
  await user.upload(upload, new File(["image"], "pic.png", { type: "image/png" }));
  expect((await screen.findAllByText("pic.png")).length).toBeGreaterThan(0);
  expect(screen.queryByLabelText("Photo storage URI (optional)")).toBeNull();
  expect(calls).toHaveBeenCalledWith("/api/backend/files", "north", expect.any(FormData));
  await user.click(await screen.findByText("Choose a held part"));
  await user.click(screen.getByText("P · Part"));
  await user.click(screen.getByText("Save evidence"));
  await screen.findByText(/Choose a part, location/);
  expect(calls.mock.calls.some(([path, , body]) => path.endsWith("/evidence") && body)).toBe(false);
  expect(screen.queryByText("S · Store")).toBeNull();
  await user.click(screen.getByText("Choose the technician holding"));
  await user.click(screen.getByText("Held · 5 on hand"));
  await user.click(screen.getByText("Save evidence"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("/api/backend/maintenance/work-orders/wo/evidence", "north", {
    photos: [{ storageUri: "aquasense-file://north/pic", caption: "Field photo" }],
    partsUsed: [{ inventoryItemId: "p", stockLocationId: "s", quantity: "1" }],
  }));
});
