import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import PlatformTenantsPage from "./page";

const utility = { id: "water", name: "North Water", code: "NW", status: "ACTIVE", nationalReportingParticipant: true };
const request = {
  id: "review", tenantId: utility.id, action: "SUSPEND", requestedByPrincipal: "maker",
  status: "PENDING", createdAt: "2026-12-01T12:00:00Z",
};
const limits = { maxCustomers: 20, maxServiceConnections: null, maxDevices: 5, maxTenantMemberships: 10 };

function setup(options: { denied?: boolean; pending?: boolean; policyError?: boolean } = {}) {
  const writes = vi.fn();
  let pending = options.pending;
  const fetch = vi.fn(async (url: string, init: RequestInit) => {
    const path = url.slice("/api/backend/platform/".length);
    const body = init.body ? JSON.parse(String(init.body)) : undefined;
    if (init.method) writes(path, init.method, body);
    switch (path) {
      case "tenants":
        if (options.denied) return Response.json({}, { status: 403 });
        return Response.json(body ? { ...utility, ...body, id: "south" } : [utility]);
      case "info": return options.policyError ? Response.json({}, { status: 500 })
        : Response.json({ tenantLifecycleRequiresApproval: true });
      case "tenant-lifecycle-requests": return Response.json(pending ? [request] : []);
      case "tenants/water/suspend":
        pending = true;
        return Response.json(utility);
      case "tenant-lifecycle-requests/review/approve":
        return Response.json({ request: { ...request, status: "APPROVED" }, tenant: { ...utility, status: "SUSPENDED" } });
      case "tenant-lifecycle-requests/review/reject": return Response.json({ ...request, status: "REJECTED" });
      case "tenants/water/workload":
        return Response.json({
          tenantId: utility.id, limits, usage: { customers: 18, serviceConnections: 1, devices: 1, tenantMemberships: 2 },
          resources: [{ resource: "customers", status: "NEAR_LIMIT" }],
        });
      case "tenants/water/quotas": return Response.json(body);
      case "tenants/water/memberships": return Response.json({ tenantId: utility.id, status: "ACTIVE" });
      default: throw new Error(`Unexpected request: ${url}`);
    }
  });
  vi.stubGlobal("fetch", fetch);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 15000, retry: false } } });
  render(<QueryClientProvider client={client}><PlatformTenantsPage /></QueryClientProvider>);
  return { user: userEvent.setup(), writes, fetch };
}

afterEach(() => vi.unstubAllGlobals());

it("does not fetch workloads, approvals or national reports for a denied operator", async () => {
  const { fetch } = setup({ denied: true });
  expect(await screen.findByText("Platform operator access required")).toBeInTheDocument();
  expect(fetch).toHaveBeenCalledTimes(1);
  expect(screen.queryByText("New tenant")).toBeNull();
});

it("validates and normalizes new utilities without a tenant header or a list reload", async () => {
  const { user, writes, fetch } = setup();
  await user.click(await screen.findByText("New tenant"));
  await user.type(screen.getByLabelText("Name"), " South Water ");
  await user.type(screen.getByLabelText("Code"), " sw ");
  const currency = screen.getByLabelText("Currency (ISO 4217)");
  await user.clear(currency);
  await user.click(screen.getByText("Create tenant"));
  expect(await screen.findByText(/three-letter currency/)).toBeInTheDocument();
  expect(writes).not.toHaveBeenCalled();
  await user.type(currency, "usd");
  await user.click(screen.getByText("Create tenant"));
  expect(await screen.findByText("South Water")).toBeInTheDocument();
  expect(writes).toHaveBeenCalledWith("tenants", "POST", {
    name: "South Water", code: "SW", timezone: "Africa/Addis_Ababa", currencyCode: "USD",
  });
  expect(fetch).toHaveBeenCalledTimes(4);
  for (const [, init] of fetch.mock.calls) expect(new Headers(init.headers).has("x-tenant-id")).toBe(false);
});

it("blocks lifecycle actions when approval policy is unavailable", async () => {
  setup({ policyError: true });
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load lifecycle policy");
  expect(screen.getByText("Suspend")).toBeDisabled();
});

it("confirms a pending suspension, then applies the approved tenant and removes the request", async () => {
  const { user, writes, fetch } = setup();
  const suspend = await screen.findByText("Suspend");
  await waitFor(() => expect(suspend).toBeEnabled());
  await user.click(suspend);
  expect(writes).not.toHaveBeenCalled();
  await user.click(screen.getByText("Submit request"));
  expect(await screen.findByText("Pending review")).toBeDisabled();
  expect(screen.getByText("ACTIVE")).toBeInTheDocument();
  await user.click(screen.getByText("Approve"));
  const dialog = within(screen.getByRole("dialog"));
  expect(dialog.getByText(/North Water.*maker/)).toBeInTheDocument();
  await user.click(dialog.getByText("Approve"));
  expect(await screen.findByText("SUSPENDED")).toBeInTheDocument();
  expect(screen.queryByText("Pending lifecycle approvals")).toBeNull();
  expect(writes.mock.calls).toEqual([
    ["tenants/water/suspend", "POST", undefined], ["tenant-lifecycle-requests/review/approve", "POST", undefined],
  ]);
  expect(fetch).toHaveBeenCalledTimes(6);
});

it("rejects without collecting an unsupported reason", async () => {
  const { user, writes } = setup({ pending: true });
  await user.click(await screen.findByText("Reject"));
  const dialog = within(screen.getByRole("dialog"));
  expect(dialog.queryByRole("textbox")).toBeNull();
  await user.click(dialog.getByText("Reject"));
  expect(await screen.findByText(/Rejected SUSPEND/)).toBeInTheDocument();
  expect(writes).toHaveBeenCalledWith("tenant-lifecycle-requests/review/reject", "POST", undefined);
});

it("fetches quotas once on demand and distinguishes blank from zero", async () => {
  const { user, writes, fetch } = setup();
  await user.click(await screen.findByText("Quotas"));
  expect(await screen.findByText("NEAR LIMIT")).toBeInTheDocument();
  await user.clear(screen.getByLabelText("Max customers"));
  await user.type(screen.getByLabelText("Max service connections"), "0");
  await user.click(screen.getByText("Save quotas"));
  expect(await screen.findByText("Saved quotas for North Water.")).toBeInTheDocument();
  expect(writes).toHaveBeenCalledWith("tenants/water/quotas", "PATCH", {
    ...limits, maxCustomers: null, maxServiceConnections: 0,
  });
  expect(fetch.mock.calls.filter(([url]) => url.endsWith("/workload"))).toHaveLength(1);
});

it("lets the server choose the default initial role and validates the identity", async () => {
  const { user, writes } = setup();
  await user.click(await screen.findByText("Grant access"));
  await user.type(screen.getByLabelText("Keycloak user ID"), "subject");
  await user.type(screen.getByLabelText("Full name"), "Ana");
  await user.type(screen.getByLabelText("Email"), "ana");
  await user.click(screen.getByText("Grant membership"));
  expect(await screen.findByText("Enter a valid email address")).toBeInTheDocument();
  expect(writes).not.toHaveBeenCalled();
  await user.type(screen.getByLabelText("Email"), "@example.com");
  await user.click(screen.getByText("Grant membership"));
  expect(await screen.findByText("Granted Ana access to North Water.")).toBeInTheDocument();
  expect(writes).toHaveBeenCalledWith("tenants/water/memberships", "POST", {
    identityProviderId: "subject", fullName: "Ana", email: "ana@example.com",
  });
});
