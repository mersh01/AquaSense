import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import TicketDetail from "./[id]/page";
import Support from "./page";

vi.mock("next/navigation", () => ({ useParams: () => ({ id: "42" }) }));
afterEach(() => vi.unstubAllGlobals());

function setup(detail = false, create = false) {
  setDevTenantId("west");
  const calls = vi.fn();
  const ticket = { id: "42", ticketNumber: "T-42", subject: "Meter issue", priority: "NORMAL", status: "OPEN" };
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    calls(url, tenantId, init.body && JSON.parse(String(init.body)));
    if (url.endsWith("/permissions")) return Response.json({ tenantId, permissionCodes: [
      Permission.supportTicketRead, ...(create ? [Permission.supportTicketCreate, Permission.customerRead, Permission.organizationRead] : []),
    ] });
    if (tenantId === "east") return new Response(null, { status: 403 });
    if (url.endsWith("/42") || init.method === "POST") return Response.json(ticket);
    if (url.endsWith("/links")) return Response.json([
      { id: "1", linkType: "INVOICE", targetAccessible: false, displayLabel: "hidden invoice", linkedEntityId: "private" },
      { id: "2", linkType: "DEVICE", targetAccessible: true, displayLabel: "Meter A", linkedEntityId: "meter" },
    ]);
    if (url.endsWith("/status-history")) return Response.json([{ id: "h", toStatus: "OPEN", notes: "Received" }]);
    if (url.includes("/customers?")) return Response.json({ content: [{ id: "c", fullName: "Jane", customerNumber: "001" }] });
    if (url.endsWith("/organization-units")) return Response.json([{ id: "u", name: "Repairs", code: "R" }]);
    if (url.endsWith("/sla/overdue")) return Response.json([ticket]);
    return Response.json({ content: [], totalPages: 2, totalElements: 21 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}>{detail ? <TicketDetail /> : <Support />}</QueryClientProvider>);
  return { calls, user: userEvent.setup() };
}

it("loads SLA tickets and pages without requesting customer data for readers", async () => {
  const { calls, user } = setup();
  expect(await screen.findByText("T-42")).toHaveAttribute("href", "/admin/support/42");
  expect(screen.queryByText("New ticket")).toBeNull();
  await user.click(await screen.findByText("Next"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("/api/backend/support/tickets?page=1&size=20", "west", undefined));
  expect(calls.mock.calls.some(([path]) => /customers|service-connections/.test(path))).toBe(false);
});

it("requires an organization when a staff ticket has no service connection", async () => {
  const { calls, user } = setup(false, true);
  await user.click(await screen.findByText("New ticket"));
  await user.click(await screen.findByText("Choose customer"));
  await user.click(screen.getByText("001 · Jane"));
  await user.type(screen.getByLabelText("Subject"), "Pressure");
  await user.type(screen.getByLabelText("Description"), "Low pressure");
  await user.click(screen.getByText("Create ticket"));
  await screen.findByText("Choose a customer and a connection or organization.");
  await user.selectOptions(screen.getByLabelText("Organization if no connection"), "u");
  await user.click(screen.getByText("Create ticket"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("/api/backend/support/tickets", "west", {
    customerId: "c", organizationUnitId: "u", category: "BILLING", priority: "NORMAL", subject: "Pressure", description: "Low pressure",
  }));
});

it("shows only accessible targets and drops ticket details when the next tenant is denied", async () => {
  const { user } = setup(true);
  await screen.findByText("Received");
  expect(await screen.findByText("INVOICE (restricted)")).toBeInTheDocument();
  expect(screen.queryByText(/hidden invoice/)).toBeNull();
  expect(screen.queryByText("Add link")).toBeNull();
  await user.click(screen.getByText("DEVICE · Meter A"));
  expect(screen.getByText("Open record")).toHaveAttribute("href", "/admin/devices/meter");
  act(() => setDevTenantId("east"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(screen.queryByText(/Meter issue/)).toBeNull();
  expect(await screen.findByRole("alert")).toHaveTextContent("403");
});
