import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import WorkOrder from "./page";

vi.mock("next/navigation", () => ({ useParams: () => ({ id: "wo" }) }));
afterEach(() => vi.unstubAllGlobals());

const orderPath = "/api/backend/maintenance/work-orders/wo";
const reviewPath = `${orderPath}/field-review`;
const processPath = `${reviewPath}/submission/process`;
const manage = Permission.maintenanceWorkOrderManage;
const meterPermissions = [
  Permission.deviceInstall, Permission.deviceUpdate, Permission.inventoryMovementManage, Permission.inventorySerialManage,
  Permission.telemetryManualSubmit,
];
const approved = {
  id: "submission", workOrderId: "wo", issueType: "METER_REPLACEMENT", status: "APPROVED",
  serialNumber: "SN-01", reading: "0.000", oldReading: "123456789012345.678", latitude: 0,
  longitude: null, replacementReason: "Damaged seal", photoCount: 2, readingStatus: null,
};

function setup(respond: (path: string) => Response, permissions: string[] = [manage]) {
  setDevTenantId("north");
  const calls = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    calls(url, tenantId, init.method ?? "GET", init.body);
    if (url.endsWith("/permissions")) {
      return Response.json({ tenantId, permissionCodes: [Permission.maintenanceWorkOrderRead, ...permissions] });
    }
    if (url === orderPath) return Response.json({ id: "wo", status: "IN_PROGRESS" });
    if (url.endsWith("/status-history") || url.endsWith("/evidence")) return Response.json([]);
    return respond(url);
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}><WorkOrder /></QueryClientProvider>);
  return { client, calls, user: userEvent.setup() };
}

it("does not fetch submissions for a work-order reader, even with meter permissions", async () => {
  const { calls } = setup(() => Response.json(approved), meterPermissions);
  await screen.findByText("No field evidence recorded.");
  expect(calls.mock.calls.some(([path]) => path.startsWith(reviewPath))).toBe(false);
  expect(screen.queryByText("Mobile field review")).toBeNull();
});

it("hides an absent review but surfaces other errors and allows retry", async () => {
  const respond = vi.fn()
    .mockReturnValueOnce(new Response(null, { status: 403 }))
    .mockReturnValueOnce(new Response(null, { status: 404 }));
  const { user, client } = setup(respond);
  expect(await screen.findByRole("alert")).toHaveTextContent(/field review.*403/);
  await user.click(screen.getByText("Retry"));
  await waitFor(() => expect(client.getQueryData(["maintenance", "north", "field-review", "wo"])).toBeNull());
  expect(screen.queryByText("Mobile field review")).toBeNull();
  expect(screen.queryByRole("alert")).toBeNull();
  expect(respond).toHaveBeenCalledTimes(2);
});

it.each(["PENDING_REVIEW", "REJECTED", "SUBMITTED", "PROCESSED"])("keeps %s read-only", async (status) => {
  setup(() => Response.json({ ...approved, status }), [manage, ...meterPermissions]);
  await screen.findByText(status.replace("_", " "));
  expect(screen.queryByText("Process submission")).toBeNull();
});

it.each(meterPermissions)("requires %s for meter processing but still shows evidence", async (missing) => {
  setup(() => Response.json(approved), [manage, ...meterPermissions.filter((code) => code !== missing)]);
  await screen.findByText("SN-01");
  expect(screen.getByText("123456789012345.678")).toBeVisible();
  expect(screen.getByText("0.000")).toBeVisible();
  expect(screen.getByText("0")).toBeVisible();
  expect(screen.queryByText("Process submission")).toBeNull();
});

it("loads scoped binary photos only when selected and releases the preview", async () => {
  const create = vi.fn(() => "blob:preview");
  const revoke = vi.fn();
  vi.stubGlobal("URL", class extends URL {
    static createObjectURL = create;
    static revokeObjectURL = revoke;
  });
  const { calls, user } = setup((path) => {
    if (path === reviewPath) return Response.json(approved);
    if (path.endsWith("/photos/0")) return new Response(null, { status: 403 });
    return new Response(new Uint8Array([1, 2]), { headers: { "Content-Type": "application/octet-stream" } });
  });
  await screen.findByText("View photo 1");
  expect(calls.mock.calls.some(([path]) => path.includes("/photos/"))).toBe(false);
  await user.click(screen.getByText("View photo 1"));
  expect(await screen.findByRole("alert")).toHaveTextContent(/photo.*403/);
  await user.click(screen.getByText("View photo 2"));
  expect(await screen.findByAltText("Field evidence photo 2")).toHaveAttribute("src", "blob:preview");
  expect(create).toHaveBeenCalledWith(expect.objectContaining({ size: 2 }));
  expect(calls).toHaveBeenCalledWith(`${reviewPath}/submission/photos/1`, "north", "GET", undefined);
  await user.click(screen.getByText("Hide photo 2"));
  expect(revoke).toHaveBeenCalledWith("blob:preview");
});

it("confirms a bodyless process request and refreshes only the affected tenant's data", async () => {
  const submission = { ...approved, issueType: "METER_INSTALLATION" };
  const { user, calls, client } = setup((path) => Response.json(path === processPath
    ? { ...submission, status: "PROCESSED", readingStatus: "PENDING" } : submission), [manage, ...meterPermissions]);
  for (const tenant of ["north", "south"]) client.setQueryData(["inventory", tenant, "stock"], []);
  await user.click(await screen.findByText("Process submission"));
  await user.click(screen.getByText("Cancel"));
  expect(calls.mock.calls.some(([, , method]) => method === "POST")).toBe(false);
  await user.click(screen.getByText("Process submission"));
  await user.click(screen.getByText("Confirm processing"));
  await screen.findByText("Field submission processed.");
  expect(screen.getByText("PROCESSED")).toBeVisible();
  expect(screen.getByText("PENDING")).toBeVisible();
  expect(screen.queryByText("Process submission")).toBeNull();
  expect(calls.mock.calls.filter(([, , method]) => method !== "GET")).toEqual([[processPath, "north", "POST", undefined]]);
  expect(calls.mock.calls.filter(([path]) => path === orderPath)).toHaveLength(2);
  expect(client.getQueryState(["inventory", "north", "stock"])?.isInvalidated).toBe(true);
  expect(client.getQueryState(["inventory", "south", "stock"])?.isInvalidated).toBe(false);
});

it("lets a manager process non-meter work and reloads the decision after a conflict without retrying", async () => {
  let status = "APPROVED";
  const { calls, user } = setup((path) => {
    if (path === processPath) {
      status = "REJECTED";
      return Response.json({ title: "Conflict" }, { status: 409 });
    }
    return Response.json({ ...approved, issueType: "INSPECTION", status });
  });
  await user.click(await screen.findByText("Process submission"));
  await user.click(screen.getByText("Confirm processing"));
  await screen.findByText("REJECTED");
  expect(await screen.findByRole("alert")).toHaveTextContent("Conflict (409)");
  expect(screen.queryByText("Field submission processed.")).toBeNull();
  expect(screen.queryByText("Process submission")).toBeNull();
  expect(calls.mock.calls.filter(([path]) => path === processPath)).toHaveLength(1);
});
