import Alerts from "@/app/admin/alerts/page";
import Audit from "@/app/admin/audit/page";
import National from "@/app/admin/national-reports/page";
import Reports from "@/app/admin/reports/page";
import Workload from "@/app/admin/workload/page";
import { HomeModuleLinks } from "@/components/layout/home-module-links";
import { ModuleSearch } from "@/components/layout/module-search";
import { NotificationCenter } from "@/components/shared/notification-center";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { afterEach, describe, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({ useSearchParams: () => new URLSearchParams("status=OPEN") }));
vi.mock("@/lib/hooks/use-session-roles", () => ({
  useIsPlatformOperator: () => false, useHasPortalAccess: () => false,
}));

afterEach(() => vi.unstubAllGlobals());

function show(ui: ReactNode, codes: string[], respond: (path: string, id: string) => Response) {
  setDevTenantId("a");
  const request = vi.fn(async (path: string, init: RequestInit) => {
    const id = new Headers(init.headers).get("x-tenant-id")!;
    if (path === "/api/backend/users/me/permissions") {
      return Response.json({ tenantId: id, permissionCodes: codes });
    }
    return respond(path, id);
  });
  vi.stubGlobal("fetch", request);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 15000 } } });
  render(<QueryClientProvider client={client}>{ui}</QueryClientProvider>);
  return request;
}

describe("operator workspace", () => {
  it("shares permission-filtered modules between the dashboard and search without requesting protected summaries", async () => {
    const user = userEvent.setup();
    const request = show(<><HomeModuleLinks platform={null} /><ModuleSearch /><NotificationCenter /></>,
      [Permission.customerRead, Permission.connectionRead], () => new Response(null, { status: 403 }));
    expect(await screen.findByRole("link", { name: "Customers" })).toHaveAttribute("href", "/admin/customers");
    expect(screen.queryByLabelText("Open notifications")).toBeNull();
    await user.keyboard("{Control>}k{/Control}");
    const search = within(screen.getByRole("dialog"));
    expect(search.queryByText("Alerts")).toBeNull();
    await user.type(search.getByRole("searchbox"), "connect");
    expect(search.getAllByRole("link")).toHaveLength(1);
    expect(search.getByRole("link")).toHaveAttribute("href", "/admin/connections");
    expect(request).toHaveBeenCalledTimes(1);
  });

  it("does not query national indicators without the separate national permission", async () => {
    const request = show(<National />, [Permission.reportDashboardRead], () => Response.json({}));
    expect(await screen.findByText("Access unavailable")).toBeInTheDocument();
    expect(request).toHaveBeenCalledTimes(1);
  });

  it("discards a previous tenant’s quota and handles a failed load without displaying zero usage", async () => {
    show(<Workload />, [Permission.tenantSettingsRead], (_, id) => id === "a"
      ? Response.json({ tenantId: id, resources: [
        { resource: "customers", usage: 90, limit: 100, utilizationPercent: 90, status: "NEAR_LIMIT" },
      ] }) : new Response(null, { status: 403 }));
    expect(await screen.findByText("NEAR LIMIT")).toBeInTheDocument();
    act(() => setDevTenantId("b"));
    expect(screen.queryByText("90 / 100")).toBeNull();
    expect(await screen.findByRole("alert")).toHaveTextContent("Could not load workload");
    expect(screen.queryByRole("progressbar")).toBeNull();
  });

  it("sends the selected organization with the tenant header and resets scope on switch", async () => {
    const request = show(<Reports />, [Permission.reportDashboardRead, Permission.organizationRead], (path, id) => {
      if (path.endsWith("organization-units")) return Response.json([{ id: "north", name: "North", code: "N", status: "ACTIVE" }]);
      const unit = new URL(path, "https://example.test").searchParams.get("organizationUnitId");
      return Response.json({
        tenantId: id, organizationUnitId: unit, coverageDescription: `${id}-${unit ?? "all"}`,
        activeConnections: 3, totalConnections: 4, installedMeters: 2, totalMeters: 4,
        totalCustomers: 4, openAlertCount: 1, computedAt: "2026-12-01T12:00:00Z",
        totalBilledAmount: "28.70", totalPaidAmount: "3.00", outstandingBilledAmount: "25.70",
        billedConsumption: "10", consumptionUnit: "m3", currencyCode: "USD", issuedInvoiceCount: 1,
      });
    });
    await screen.findByText(/a-all/);
    await userEvent.selectOptions(screen.getByRole("combobox"), "north");
    expect(await screen.findByText(/a-north/)).toBeInTheDocument();
    expect(screen.getByText("25.70 USD")).toBeInTheDocument();
    act(() => setDevTenantId("b"));
    expect(await screen.findByText(/b-all/)).toBeInTheDocument();
    expect(screen.getByRole("combobox")).toHaveValue("");
    expect(request.mock.calls.some(([path, init]) =>
      path.includes("organizationUnitId") && new Headers(init.headers).get("x-tenant-id") === "b")).toBe(false);
  });

  it("opens the server-filtered queue from notifications and exposes loading failures", async () => {
    const request = show(<Alerts />, [Permission.alertRead], () => new Response(null, { status: 503 }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Could not load alerts");
    expect(screen.getByLabelText("Alert status")).toHaveValue("OPEN");
    expect(request.mock.calls[1][0]).toContain("status=OPEN");
    expect(screen.queryByText("Raise Alert")).toBeNull();
  });

  it("requests later audit pages from the API and resets pagination when filtering", async () => {
    const request = show(<Audit />, [Permission.auditLogRead], (path) => {
      if (path.includes("filter-options")) {
        return Response.json({ actions: ["EVENT_0", "X"], resourceTypes: ["TEST"] });
      }
      const page = path.includes("page=1") ? 1 : 0;
      return Response.json({ totalElements: 21, totalPages: 2, page, size: 20,
        content: [{ id: "id", action: `EVENT_${page}`, resourceType: "TEST", newValues: { enabled: true } }] });
    });
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Next" }));
    await user.click(await screen.findByText("EVENT_1"));
    expect(screen.getByRole("dialog")).toHaveTextContent("enabled");
    await user.click(screen.getByLabelText("Close drawer"));
    await user.click(screen.getByLabelText("Action"));
    await user.click(await screen.findByRole("button", { name: "X" }));
    await waitFor(() => expect(request.mock.calls.some(([path]) => String(path).includes("page=0") && String(path).includes("action=X"))).toBe(true));
    expect(await screen.findByText("EVENT_0")).toBeInTheDocument();
  });

  it("generates an alert dedupe key instead of asking for one", async () => {
    const request = show(<Alerts />, [Permission.alertRead, Permission.alertCreate], () =>
      Response.json({ content: [], totalElements: 0, totalPages: 0, id: "a1" }));
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Raise Alert" }));
    expect(screen.queryByLabelText("Dedupe Key (optional)")).toBeNull();
    await user.type(screen.getByLabelText("Title"), "North leak");
    await user.click(screen.getAllByRole("button", { name: "Raise Alert" }).at(-1)!);
    await waitFor(() => expect(request.mock.calls.some(([, init]) => init?.method === "POST")).toBe(true));
    const posted = request.mock.calls.find(([, init]) => init?.method === "POST")![1];
    expect(JSON.parse(String(posted.body))).toMatchObject({
      alertType: "POTENTIAL_LEAK",
      title: "North leak",
      dedupeKey: "potential_leak:north-leak",
    });
  });
});
