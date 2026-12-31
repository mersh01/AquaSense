import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import Inventory from "./page";

afterEach(() => vi.unstubAllGlobals());

function setup(reviewer: string, movement = false, countMode?: "open" | "legacy") {
  setDevTenantId("north");
  const calls = vi.fn();
  const session = { id: "count", createdBy: "maker", status: countMode === "open" ? "OPEN" : "SUBMITTED", stockLocationId: "site", stockLocationName: "Main" };
  let matched = countMode === "legacy";
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    const path = url.split("?")[0].replace("/api/backend/", "");
    calls(path, tenantId, init.body && JSON.parse(String(init.body)));
    if (path === "users/me/permissions") return Response.json({ tenantId, permissionCodes: [
      Permission.inventoryItemRead, Permission.inventoryStockCountRead, Permission.inventoryStockCountApprove,
      ...(countMode ? [Permission.inventoryLocationRead, Permission.inventoryStockCountManage] : []),
      ...(movement ? [Permission.inventoryLocationRead, Permission.inventoryMovementManage] : []),
    ] });
    if (path === "users/me") return Response.json({ id: reviewer });
    if (path === "inventory/stock-counts") return Response.json({ content: [session], totalElements: 1 });
    if (path === "inventory/stock-counts/count/lines") {
      matched = true;
      return Response.json({ lineStatus: "NO_VARIANCE" });
    }
    if (path === "inventory/stock-counts/count/submit") {
      session.status = "CLOSED";
      return Response.json(session);
    }
    if (path === "inventory/stock-counts/count" && matched) {
      return new Response(`{"session":${JSON.stringify(session)},"lines":[{"id":"line","inventoryItemId":"part",
        "systemQuantityOnHand":9999999999999999.0001,"countedQuantity":9999999999999999.0001,
        "varianceQuantity":0.0000,"lineStatus":"NO_VARIANCE"}]}`, { headers: { "Content-Type": "application/json" } });
    }
    if (path === "inventory/stock-counts/count") return Response.json({ session, lines: [
      { id: "line", inventoryItemId: "part", itemCode: "V1", itemName: "Valve", countedQuantity: "10", varianceQuantity: "-2", lineStatus: "PENDING" },
    ] });
    if (init.method === "POST") return Response.json({});
    if (path === "inventory/items") return Response.json({ totalElements: 1, content: [
      { id: "part", name: "Valve", itemCode: "V1", status: "ACTIVE", tracksSerial: false },
    ] });
    if (path === "inventory/locations") return Response.json({ totalElements: 1, content: [
      { id: "site", name: "Main", code: "A", status: "ACTIVE" },
    ] });
    return new Response(null, { status: 403 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}><Inventory /></QueryClientProvider>);
  return { user: userEvent.setup(), calls, client };
}

it("preserves four decimal places through entry, display and matched submission", async () => {
  const { user, calls } = setup("maker", false, "open");
  await user.click(await screen.findByText("View count"));
  await user.click(await screen.findByLabelText("Count item"));
  await user.click(await screen.findByRole("button", { name: "V1 · Valve" }));
  const input = screen.getByLabelText("Counted quantity");
  await user.type(input, "5.00001");
  await user.click(screen.getByText("Save line"));
  await screen.findByText(/up to 16 whole digits/);
  expect(calls.mock.calls.some(([path]) => path.endsWith("/lines"))).toBe(false);
  await user.clear(input);
  await user.type(input, "9999999999999999.0001");
  await user.click(screen.getByText("Save line"));
  expect(await screen.findAllByText("9999999999999999.0001")).toHaveLength(2);
  expect(calls).toHaveBeenCalledWith("inventory/stock-counts/count/lines", "north", {
    inventoryItemId: "part", countedQuantity: "9999999999999999.0001",
  });
  await user.click(screen.getByText("Close matched count"));
  await screen.findByText("CLOSED");
  expect(screen.queryByText("Save line")).toBeNull();
});

it("lets a count manager finish a previously submitted match without an approval", async () => {
  const { user, calls } = setup("maker", false, "legacy");
  await user.click(await screen.findByText("View count"));
  await user.click(await screen.findByText("Close matched count"));
  await screen.findByText("CLOSED");
  expect(calls.mock.calls.some(([path]) => path === "users/me" || path.endsWith("/approve"))).toBe(false);
});

it("allows a checker without count management to reject a pending line with a reason", async () => {
  const { user, calls } = setup("checker");
  expect(await screen.findByText("Main")).toBeInTheDocument();
  await user.click(await screen.findByText("View count"));
  expect(await screen.findAllByText("V1")).not.toHaveLength(0);
  await user.click(await screen.findByText("Reject"));
  expect(screen.getByRole("dialog")).toHaveTextContent("Item V1");
  const dialog = within(screen.getByRole("dialog"));
  const submit = dialog.getByRole("button", { name: "Reject" });
  expect(submit).toBeDisabled();
  await user.type(dialog.getByRole("textbox"), " Recount ");
  await user.click(submit);
  await waitFor(() => expect(calls).toHaveBeenCalledWith("inventory/stock-counts/count/lines/line/reject", "north", { reason: "Recount" }));
  expect(screen.queryByText("Save line")).toBeNull();
  expect(calls.mock.calls.some(([path]) => /movements|balances|serials|locations/.test(path))).toBe(false);
});

it("does not let the creator review a submitted count", async () => {
  const { user, client } = setup("maker");
  await user.click(await screen.findByText("View count"));
  await screen.findByText("PENDING");
  await waitFor(() => expect(client.getQueryData(["stock-reviewer", "north"])).toBe("maker"));
  expect(screen.queryByText("Approve")).toBeNull();
  expect(screen.queryByText("Reject")).toBeNull();
});

it("drops a pending approval on tenant change", async () => {
  const { user, calls } = setup("checker");
  await user.click(await screen.findByText("View count"));
  await user.click(await screen.findByText("Approve"));
  expect(screen.getByRole("dialog")).toBeInTheDocument();
  act(() => setDevTenantId("south"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(calls.mock.calls.some(([path]) => path.endsWith("/approve"))).toBe(false);
});

it("validates stock quantities and posts decimals without converting to floating point", async () => {
  const { user, calls } = setup("maker", true);
  await user.click(await screen.findByRole("tab", { name: "Stock" }));
  await user.click(await screen.findByText("Record stock"));
  await user.click(await screen.findByText("Choose item"));
  await user.click(screen.getByText("V1 · Valve"));
  await user.click(screen.getByLabelText("Location"));
  await user.click(await screen.findByRole("button", { name: "A · Main" }));
  const input = screen.getByLabelText("Quantity");
  await user.clear(input);
  await user.type(input, "0");
  await user.click(screen.getByText("Record receipt"));
  await screen.findByText("Enter a positive quantity.");
  expect(calls.mock.calls.some(([path]) => path.endsWith("/receipt"))).toBe(false);
  await user.clear(input);
  await user.type(input, "2.5000");
  await user.click(screen.getByText("Record receipt"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("inventory/movements/receipt", "north", {
    inventoryItemId: "part", stockLocationId: "site", quantity: "2.5000",
  }));
});
