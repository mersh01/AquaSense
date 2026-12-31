import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { MaterialRequests } from "./material-requests";

afterEach(() => vi.unstubAllGlobals());

it("requires a work order id when purpose is customer work order", async () => {
  setDevTenantId("north");
  vi.stubGlobal("fetch", async (url: string) => {
    const path = url.split("?")[0].replace("/api/backend/", "");
    if (path === "users/me/permissions") {
      return Response.json({
        tenantId: "north",
        permissionCodes: [Permission.inventoryMaterialRead, Permission.inventoryMaterialRequest],
      });
    }
    if (path === "users/me") return Response.json({ id: "user-1" });
    if (path === "tenant/members") return Response.json([]);
    if (path === "inventory/material-requests") return Response.json({ content: [], totalElements: 0 });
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
  const user = userEvent.setup();
  await user.selectOptions(await screen.findByLabelText("Issue from store"), "store");
  await user.selectOptions(screen.getByLabelText("Purpose"), "CUSTOMER_WORK_ORDER");
  await user.selectOptions(screen.getByLabelText("Item"), "part");
  await user.type(screen.getByLabelText("Quantity"), "1");
  await user.click(screen.getByRole("button", { name: "Submit request" }));
  expect(await screen.findByText("Enter the work order ID.")).toBeInTheDocument();
});
