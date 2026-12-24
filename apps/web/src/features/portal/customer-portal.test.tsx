import CustomerPortalPage from "@/app/portal/page";
import { portalPermissions as access } from "@/lib/api/portal";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

const account = {
  customer: { customerNumber: "C-9", fullName: "Customer One", status: "ACTIVE" },
  accounts: [{ id: "a", accountNumber: "A-42", status: "ACTIVE" }],
  connections: [
    { id: "c1", connectionNumber: "SC-1", status: "ACTIVE" },
    { id: "c2", connectionNumber: "SC-2", status: "ACTIVE" },
  ],
};
const requests = "/api/backend/me/portal/service-requests";
const tickets = "/api/backend/me/support/tickets";
const invoices = "/api/backend/me/portal/invoices";
const invoice = { id: "i1", invoiceNumber: "INV-1", totalAmount: "23.40", balanceDue: "13.40", currencyCode: "ETB" };
const ticket = { id: "t1", ticketNumber: "TK-1", subject: "Billing question", status: "OPEN", priority: "NORMAL" };
const request = { id: "r1", issueType: "LEAK_REPORT", status: "OPEN", description: "Pipe leak", priority: "URGENT" };

function page(content: unknown[], index = 0, totalPages = 1) {
  return Response.json({ content, page: index, size: 20, totalElements: totalPages > 1 ? 21 : content.length, totalPages });
}

type Call = { url: string; tenant: string | null; method: string; body?: unknown };

function setup(permissionCodes: string[] | number, respond: (call: Call) => Response, tenantId = "utility") {
  setDevTenantId(tenantId);
  const calls: Call[] = [];
  const fetch = vi.fn(async (url: string, init: RequestInit) => {
    const tenant = new Headers(init.headers).get("x-tenant-id");
    if (url === "/api/backend/users/me/permissions") {
      return typeof permissionCodes === "number"
        ? new Response(null, { status: permissionCodes })
        : Response.json({ tenantId: tenant, permissionCodes });
    }
    const call = { url, tenant, method: init.method ?? "GET", body: init.body ? JSON.parse(String(init.body)) : undefined };
    calls.push(call);
    return respond(call);
  });
  vi.stubGlobal("fetch", fetch);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 15_000, retry: false } } });
  render(<QueryClientProvider client={client}><CustomerPortalPage /></QueryClientProvider>);
  return { user: userEvent.setup(), calls, fetch };
}

afterEach(() => vi.unstubAllGlobals());

it("makes no request without a tenant, then denies admin-only permissions", async () => {
  const { fetch, calls } = setup([Permission.supportTicketRead, Permission.billingInvoiceRead], () => page([]), "");
  expect(screen.getByText(/Select an active tenant/)).toBeInTheDocument();
  expect(fetch).not.toHaveBeenCalled();
  act(() => setDevTenantId("utility"));
  expect(await screen.findByText("Customer portal access unavailable")).toBeInTheDocument();
  expect(calls).toEqual([]);
});

it("does not load portal records after a permission denial", async () => {
  const { calls } = setup(403, () => page([]));
  expect(await screen.findByRole("alert")).toHaveTextContent("Access denied");
  expect(calls).toEqual([]);
});

it("never requests consumption or offers submissions without a linked connection", async () => {
  const { calls } = setup(
    [access.account, access.consumption, access.submitRequest, access.openTicket],
    () => Response.json({ ...account, connections: [] }),
  );
  expect(await screen.findByText("No service connections linked")).toBeInTheDocument();
  expect(screen.queryByRole("button", { name: /New/ })).toBeNull();
  expect(calls.map(({ url }) => url)).toEqual([
    "/api/backend/me/portal/work-reviews?page=0&size=10",
    "/api/backend/me/portal/account",
  ]);
});

it("loads invoice pages and details independently, clearing them on tenant change", async () => {
  const { user, calls } = setup([access.invoices], ({ url, tenant }) => {
    if (tenant === "another") return page([]);
    if (url === `${invoices}/i1`) return Response.json({ ...invoice, items: [{ description: "Water charge", amount: "23.40" }] });
    if (url === `${invoices}?page=1&size=20`) return page([invoice], 1, 2);
    return page([{ ...invoice, id: "i2", invoiceNumber: "INV-2" }], 0, 2);
  });
  await user.click(await screen.findByRole("button", { name: "Next" }));
  await user.click(await screen.findByRole("button", { name: "View invoice INV-1" }));
  expect(await screen.findByText("Water charge")).toBeInTheDocument();
  expect(within(screen.getByRole("dialog")).getByText("13.40 ETB")).toBeInTheDocument();
  act(() => setDevTenantId("another"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(screen.queryByText("INV-1")).toBeNull();
  expect(await screen.findByText("No issued invoices yet.")).toBeInTheDocument();
  expect(calls.map(({ tenant, url }) => [tenant, url])).toEqual([
    ["utility", `${invoices}?page=0&size=20`], ["utility", `${invoices}?page=1&size=20`],
    ["utility", `${invoices}/i1`], ["another", `${invoices}?page=0&size=20`],
  ]);
});

it("shows full-period consumption and the excluded volume separately beyond 500 readings", async () => {
  setup([access.account, access.consumption], ({ url }) => {
    if (url.endsWith("/account")) return Response.json(account);
    return new Response(`{"hasActiveMeter":true,"externalDeviceId":"M-1","billableConsumption":511.000000,
      "unit":"m³","billableIntervalCount":500,"anomalyIntervalCount":1,"excludedAnomalyVolume":9.000000}`);
  });
  expect(await screen.findByText("511.000000 m³")).toBeInTheDocument();
  expect(screen.getByText("Excluded from the total: 9.000000 m³")).toBeInTheDocument();
  expect(screen.queryByText(/first 500 readings/)).toBeNull();
});

it("limits consumption to listed connections and complete UTC date ranges", async () => {
  const { user, calls } = setup([access.account, access.consumption], ({ url }) => {
    if (url.endsWith("/account")) return Response.json(account);
    if (url.endsWith("=c1")) return Response.json({ hasActiveMeter: false });
    return Response.json({ hasActiveMeter: true, externalDeviceId: "M-2", billableConsumption: "4.2", unit: "m³", billableIntervalCount: 7 });
  });
  expect(await screen.findByText("No active meter on this connection")).toBeInTheDocument();
  await user.selectOptions(screen.getByRole("combobox", { name: /Service connection/ }), "c2");
  expect(await screen.findByText("4.2 m³")).toBeInTheDocument();
  fireEvent.change(screen.getByLabelText("From date"), { target: { value: "2026-03-04" } });
  expect(screen.queryByText("4.2 m³")).toBeNull();
  expect(calls).toHaveLength(3);
  fireEvent.change(screen.getByLabelText("To date"), { target: { value: "2026-03-04" } });
  expect(await screen.findByText("M-2")).toBeInTheDocument();
  const params = new URL(calls[3].url, "https://example.test").searchParams;
  expect(Object.fromEntries(params)).toEqual({
    serviceConnectionId: "c2", measuredFrom: "2026-03-04T00:00:00Z", measuredTo: "2026-03-04T23:59:59.999999Z",
  });
  expect(screen.queryByText("New service request")).toBeNull();
});

it("keeps readable history available on account failure but never offers a connection mutation", async () => {
  const { user, calls } = setup(Object.values(access), ({ url }) => {
    if (url.endsWith("/account")) return new Response(null, { status: 403 });
    if (url.startsWith(requests)) return new Response(null, { status: 503 });
    if (url === `${tickets}/t1`) return Response.json({ ...ticket, description: "Please check my bill", slaResponseDueAt: "2026-03-05T10:00:00Z" });
    return url.startsWith(tickets) ? page([ticket]) : page([]);
  });
  expect(await screen.findByText("Unable to load service requests.")).toBeInTheDocument();
  expect(screen.queryByText("No service requests submitted yet.")).toBeNull();
  expect(screen.queryByText("New support ticket")).toBeNull();
  expect(screen.queryByText("New service request")).toBeNull();
  expect(calls.some(({ url }) => url.includes("consumption"))).toBe(false);
  await user.click(await screen.findByRole("button", { name: "View ticket TK-1" }));
  expect(await screen.findByText("Please check my bill")).toBeInTheDocument();
  expect(screen.getByText(/Response due:/)).toBeInTheDocument();
});

it("submits a trimmed request for the chosen connection and refreshes progress", async () => {
  let submitted = false;
  const { user, calls } = setup([access.account, access.requests, access.submitRequest], ({ url, method }) => {
    if (url.endsWith("/account")) return Response.json(account);
    if (method === "POST") {
      submitted = true;
      return Response.json(request, { status: 201 });
    }
    if (url === `${requests}/r1`) return Response.json({ ...request, workOrderStatus: "SCHEDULED", workOrderScheduledAt: "2026-03-05T10:00:00Z" });
    return page(submitted ? [request] : []);
  });
  await user.selectOptions(await screen.findByRole("combobox", { name: /Service connection/ }), "c2");
  await user.click(screen.getByText("New service request"));
  expect(screen.getByText("Connection SC-2")).toBeInTheDocument();
  await user.click(screen.getByText("Submit request"));
  expect(await screen.findByText("Describe the issue.")).toBeInTheDocument();
  expect(calls.some(({ method }) => method === "POST")).toBe(false);
  await user.selectOptions(screen.getByLabelText("Priority"), "URGENT");
  await user.type(screen.getByLabelText("Description"), " Pipe leak ");
  await user.click(screen.getByText("Submit request"));
  expect(await screen.findByText("Service request submitted.")).toBeInTheDocument();
  expect(calls.filter(({ method }) => method === "POST")).toEqual([{
    tenant: "utility", url: requests, method: "POST",
    body: { serviceConnectionId: "c2", issueType: "LEAK_REPORT", description: "Pipe leak", priority: "URGENT" },
  }]);
  await user.click(await screen.findByRole("button", { name: /View request/ }));
  expect(await screen.findByText("Work scheduled for")).toBeInTheDocument();
});

it("allows ticket creation without ticket read, retains failed drafts and clears drafts on tenant changes", async () => {
  const { user, calls } = setup([access.account, access.openTicket], ({ method }) => (
    method === "POST" ? new Response(null, { status: 400 }) : Response.json(account)
  ));
  await user.click(await screen.findByText("New support ticket"));
  expect(screen.queryByRole("option", { name: "Urgent" })).toBeNull();
  await user.type(screen.getByLabelText("Subject"), " Help ");
  await user.type(screen.getByLabelText("Description"), " Low flow ");
  await user.click(screen.getByText("Open ticket"));
  expect(await screen.findByRole("alert")).toHaveTextContent("Submission failed");
  expect(screen.getByLabelText("Subject")).toHaveValue(" Help ");
  expect(calls.map(({ url }) => url)).toEqual(["/api/backend/me/portal/account", tickets]);
  expect(calls[1].body).toEqual({ serviceConnectionId: "c1", category: "SERVICE", subject: "Help", description: "Low flow", priority: "NORMAL" });
  act(() => setDevTenantId("another"));
  expect(screen.queryByRole("dialog")).toBeNull();
  await user.click(await screen.findByText("New support ticket"));
  await waitFor(() => expect(screen.getByLabelText("Subject")).toHaveValue(""));
});

it("validates the subject limit and refreshes self-service tickets only after creation", async () => {
  let opened = false;
  const { user, calls } = setup([access.account, access.tickets, access.openTicket], ({ url, method }) => {
    if (url.endsWith("/account")) return Response.json(account);
    if (method === "POST") {
      opened = true;
      return Response.json(ticket, { status: 201 });
    }
    return page(opened ? [ticket] : []);
  });
  await user.click(await screen.findByText("New support ticket"));
  fireEvent.change(screen.getByLabelText("Subject"), { target: { value: "a".repeat(201) } });
  fireEvent.change(screen.getByLabelText("Description"), { target: { value: "Please check my bill" } });
  await user.click(screen.getByText("Open ticket"));
  expect(await screen.findByText("Use at most 200 characters.")).toBeInTheDocument();
  expect(opened).toBe(false);
  fireEvent.change(screen.getByLabelText("Subject"), { target: { value: ticket.subject } });
  await user.click(screen.getByText("Open ticket"));
  expect(await screen.findByText("Support ticket opened.")).toBeInTheDocument();
  expect(await screen.findByText("TK-1")).toBeInTheDocument();
  expect(calls.filter(({ url }) => url === `${tickets}?page=0&size=20`)).toHaveLength(2);
});
