import { setDevTenantId } from "@/lib/dev/tenant-session";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import { ItemRegistration } from "./inventory-catalog";

afterEach(() => vi.unstubAllGlobals());

it("posts a new inventory item from the catalog form", async () => {
  setDevTenantId("north");
  const calls = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const path = url.split("?")[0].replace("/api/backend/", "");
    calls(path, init.method, init.body && JSON.parse(String(init.body)));
    if (path === "inventory/items" && init.method === "POST") {
      return Response.json({
        id: "item-1", itemCode: "VLV-01", name: "Valve", category: "PART", unitOfMeasure: "EACH",
        tracksSerial: false, minimumStock: null, status: "ACTIVE",
      });
    }
    return new Response(null, { status: 403 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><ItemRegistration tenantId="north" /></QueryClientProvider>);
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Item code"), "VLV-01");
  await user.type(screen.getByLabelText("Name"), "Valve");
  await user.type(screen.getByLabelText("Category"), "PART");
  await user.type(screen.getByLabelText("Unit of measure"), "EACH");
  await user.click(screen.getByText("Create item"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("inventory/items", "POST", {
    itemCode: "VLV-01", name: "Valve", category: "PART", unitOfMeasure: "EACH", tracksSerial: false,
  }));
  await screen.findByText(/Added Valve/);
});