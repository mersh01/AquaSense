import ConnectionsAdminPage from "@/app/admin/connections/page";
import ConnectionDetailPage from "@/app/admin/connections/[connectionId]/page";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({ useParams: () => ({ connectionId: "c" }) }));
afterEach(() => vi.unstubAllGlobals());

function setup(...permissions: string[]) {
  setDevTenantId("one");
  const connection = { id: "c", connectionNumber: "SC-42", status: "ACTIVE" };
  const request = { id: "r", connectionId: "c", connectionNumber: "SC-42", fromStatus: "ACTIVE", toStatus: "SUSPENDED" };
  const writes = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) return Response.json({ tenantId, permissionCodes: [Permission.connectionRead, ...permissions] });
    if (init.method) {
      writes(url, tenantId, JSON.parse(String(init.body)));
      return Response.json(init.method === "PATCH" ? { connection, pendingStatusChangeRequest: request } : { status: "REJECTED" });
    }
    if (url.endsWith("status-change-requests")) return Response.json([request]);
    if (url.endsWith("status-history")) return Response.json([{ id: "h", toStatus: "ACTIVE", notes: "Started" }]);
    if (url.includes("customers?")) return Response.json({
      content: [{ id: "11111111-1111-4111-8111-111111111111", customerNumber: "C-1", fullName: "River", status: "ACTIVE" }],
      totalPages: 1, totalElements: 1,
    });
    if (url.includes("/accounts")) return Response.json([{ id: "11111111-1111-4111-8111-111111111111", accountNumber: "AC-1", status: "ACTIVE" }]);
    if (url.endsWith("organization-units")) return Response.json([{
      id: "11111111-1111-4111-8111-111111111111", name: "North", code: "N", status: "ACTIVE",
    }]);
    return Response.json({ content: [connection], totalPages: 1, totalElements: 1 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 60000, retry: false } } });
  render(<QueryClientProvider client={client}><ConnectionsAdminPage /></QueryClientProvider>);
  return { user: userEvent.setup(), writes };
}

it("allows readers to open history without offering status or registration actions", async () => {
  const { user } = setup();
  await user.click(await screen.findByText("History"));
  expect(await screen.findByText("Started")).toBeInTheDocument();
  expect(screen.queryByText("Suspend")).toBeNull();
  expect(screen.queryByText("Register connection")).toBeNull();
});

it("confirms suspension and distinguishes an approval request from an applied change", async () => {
  const { user, writes } = setup(Permission.connectionUpdate);
  await user.click(await screen.findByText("Suspend"));
  expect(writes).not.toHaveBeenCalled();
  await user.click(within(screen.getByRole("dialog")).getByText("Suspend"));
  await screen.findByText(/submitted for approval/);
  expect(writes).toHaveBeenCalledWith("/api/backend/service-connections/c", "one", expect.objectContaining({ status: "SUSPENDED" }));
});

it("requires rejection notes and abandons unconfirmed changes when the tenant switches", async () => {
  const { user, writes } = setup(Permission.connectionStatusApprove);
  expect(await screen.findByText("SC-42")).toBeInTheDocument();
  await user.click(await screen.findByText("Reject"));
  const dialog = within(screen.getByRole("dialog"));
  expect(dialog.getByText("Reject")).toBeDisabled();
  await user.type(dialog.getByRole("textbox"), "No evidence");
  act(() => setDevTenantId("two"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(writes).not.toHaveBeenCalled();
});

it("validates a coordinate pair before registering and preserves zero coordinates", async () => {
  const { user, writes } = setup(Permission.connectionCreate, Permission.customerRead, Permission.organizationRead);
  await user.click(await screen.findByText("Select a customer"));
  await user.click(await screen.findByText("C-1 — River"));
  await user.selectOptions(screen.getByLabelText("Account"), "11111111-1111-4111-8111-111111111111");
  await user.selectOptions(screen.getByLabelText("Organization unit"), "11111111-1111-4111-8111-111111111111");
  await user.type(screen.getByLabelText("Connection number"), "SC-A");
  await user.type(screen.getByLabelText("Latitude (optional)"), "0");
  await user.click(screen.getByText("Register connection"));
  await screen.findByText(/Provide both latitude/);
  expect(writes).not.toHaveBeenCalled();
  await user.type(screen.getByLabelText("Longitude (optional)"), "3");
  await user.click(screen.getByText("Register connection"));
  await waitFor(() => expect(writes).toHaveBeenCalledWith("/api/backend/service-connections", "one",
    expect.objectContaining({ serviceLatitude: 0, serviceLongitude: 3, serviceLocationSource: "REGISTRATION" })));
});

it("updates the service location without calling unrelated device or GIS APIs", async () => {
  setDevTenantId("one");
  const requests = vi.fn(async (url: string, init: RequestInit) => {
    if (url.endsWith("permissions")) return Response.json({ tenantId: "one", permissionCodes: [Permission.connectionRead, Permission.connectionUpdate] });
    if (url.endsWith("history")) return Response.json([]);
    return Response.json({ id: "c", connectionNumber: "SC-A", status: "ACTIVE", organizationUnitId: "org", ...JSON.parse(String(init.body ?? "{}")) });
  });
  vi.stubGlobal("fetch", requests);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 60000, retry: false } } });
  render(<QueryClientProvider client={client}><ConnectionDetailPage /></QueryClientProvider>);
  const user = userEvent.setup();
  await user.type(await screen.findByLabelText("Latitude"), "10");
  await user.type(screen.getByLabelText("Longitude"), "30");
  await user.click(screen.getByText("Save location"));
  await screen.findByText("Location saved.");
  const patch = requests.mock.calls.find(([url]) => url.endsWith("service-location"))![1];
  expect(JSON.parse(String(patch.body))).toEqual({ latitude: 10, longitude: 30, locationSource: "FIELD_SURVEY" });
  expect(requests.mock.calls.some(([url]) => url.includes("device-installations") || url.includes("gis/"))).toBe(false);
});
