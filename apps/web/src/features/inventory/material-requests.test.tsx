import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { MaterialRequests } from "./material-requests";

afterEach(() => vi.unstubAllGlobals());

function setup(onSubmit?: (body: unknown) => void) {
  setDevTenantId("north");
  vi.stubGlobal("fetch", async (url: string, init?: RequestInit) => {
    const path = url.split("?")[0].replace("/api/backend/", "");
    if (path === "users/me/permissions") {
      return Response.json({
        tenantId: "north",
        permissionCodes: [Permission.inventoryMaterialRead, Permission.inventoryMaterialRequest],
      });
    }
    if (path === "users/me") return Response.json({ id: "user-1" });
    if (path === "tenant/members") return Response.json([]);
    if (path === "inventory/material-requests" && (init?.method ?? "GET") === "GET") {
      return Response.json({ content: [], totalElements: 0 });
    }
    if (path === "inventory/material-requests" && init?.method === "POST") {
      onSubmit?.(typeof init.body === "string" ? JSON.parse(init.body) : init.body);
      return Response.json({ request: { id: "mr-1" }, lines: [] });
    }
    if (path === "inventory/material-requests/open-work-orders") {
      return Response.json([{
        id: "wo-1",
        number: "WO-2026-00001",
        issueType: "LEAK",
        connectionAddress: "12 West St",
        status: "ASSIGNED",
        organizationUnitId: "org",
      }]);
    }
    if (path === "inventory/material-holdings") {
      return Response.json({
        holderUserId: "user-1", custodyStockLocationId: null,
        quantityHoldings: [], serialHoldings: [], awaitingReceipt: [],
      });
    }
    return new Response(null, { status: 403 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={client}>
      <MaterialRequests
        tenantId="north"
        items={[{
          id: "part", itemCode: "V1", name: "Valve", category: "PART", unitOfMeasure: "EACH",
          tracksSerial: false, minimumStock: null, status: "ACTIVE",
        }]}
        locations={[{ id: "store", organizationUnitId: "org", name: "Main", code: "WH", status: "ACTIVE" }]}
        itemLabel={(id) => id}
        locationLabel={(id) => id}
      />
    </QueryClientProvider>,
  );
}

it("requires a work order when purpose is customer work order", async () => {
  setup();
  const user = userEvent.setup();
  await user.click(await screen.findByLabelText("Issue from store"));
  await user.click(await screen.findByRole("button", { name: "WH · Main" }));
  await user.selectOptions(screen.getByLabelText("Purpose"), "CUSTOMER_WORK_ORDER");
  await user.click(screen.getByLabelText("Item"));
  await user.click(await screen.findByRole("button", { name: "V1 · Valve" }));
  await user.type(screen.getByLabelText("Quantity"), "1");
  await user.click(screen.getByRole("button", { name: "Submit request" }));
  expect(await screen.findByText("Choose a work order.")).toBeInTheDocument();
});

it("submits the selected open work order id", async () => {
  const submitted = vi.fn();
  setup(submitted);
  const user = userEvent.setup();
  await user.click(await screen.findByLabelText("Issue from store"));
  await user.click(await screen.findByRole("button", { name: "WH · Main" }));
  await user.selectOptions(screen.getByLabelText("Purpose"), "CUSTOMER_WORK_ORDER");
  await user.click(await screen.findByLabelText("Work order"));
  await user.click(await screen.findByRole("button", { name: "WO-2026-00001 · LEAK · 12 West St ASSIGNED" }));
  await user.click(screen.getByLabelText("Item"));
  await user.click(await screen.findByRole("button", { name: "V1 · Valve" }));
  await user.type(screen.getByLabelText("Quantity"), "1");
  await user.click(screen.getByRole("button", { name: "Submit request" }));
  await waitFor(() => expect(submitted).toHaveBeenCalled());
  expect(submitted.mock.calls[0][0]).toMatchObject({ workOrderId: "wo-1" });
});
