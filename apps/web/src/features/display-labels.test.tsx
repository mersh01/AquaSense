import InvoiceDetailPage from "@/app/admin/billing/invoices/[invoiceId]/page";
import ConnectionDetailPage from "@/app/admin/connections/[connectionId]/page";
import Gis from "@/app/admin/gis/page";
import WorkOrder from "@/app/admin/maintenance/work-orders/[id]/page";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { afterEach, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({
  useParams: () => ({ invoiceId: "invoice", connectionId: "conn", id: "wo" }),
}));
vi.mock("@/components/gis/StreetMap", () => ({
  StreetMap: () => <div>map</div>,
}));

afterEach(() => vi.unstubAllGlobals());

function renderPage(page: React.ReactNode) {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}>{page}</QueryClientProvider>);
}

it("shows invoice period, connection and replacement labels instead of IDs", async () => {
  setDevTenantId("utility");
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) {
      return Response.json({ tenantId, permissionCodes: [Permission.billingInvoiceRead, Permission.connectionRead] });
    }
    return Response.json({
      id: "invoice", invoiceNumber: "INV-1", billingPeriodId: "period-id", billingPeriodName: "August 2026",
      serviceConnectionId: "conn-id", connectionNumber: "SC-88", replacesInvoiceId: "old-id",
      replacesInvoiceNumber: "INV-0", status: "ISSUED", currencyCode: "ETB", totalAmount: "10.00",
      paidAmount: "0.00", balanceDue: "10.00", taxAmount: "0.00", vatRatePercent: "0",
      tariffName: "Water", tariffCode: "W", billableConsumption: "1", consumptionUnit: "m3",
      measuredFrom: "2026-08-01", measuredTo: "2026-08-31", issueDate: "2026-09-01", dueDate: "2026-09-15",
      items: [], adjustments: [],
    });
  });
  renderPage(<InvoiceDetailPage />);
  expect(await screen.findByText("Period: August 2026")).toBeInTheDocument();
  expect(screen.getByText("SC-88")).toBeInTheDocument();
  expect(screen.getByText("Replaces invoice INV-0")).toBeInTheDocument();
  expect(screen.queryByText("period-id")).toBeNull();
  expect(screen.queryByText("conn-id")).toBeNull();
});

it("shows registered material item and serial labels on a connection", async () => {
  setDevTenantId("one");
  vi.stubGlobal("fetch", async (url: string) => {
    if (url.endsWith("permissions")) {
      return Response.json({
        tenantId: "one",
        permissionCodes: [Permission.connectionRead, Permission.inventoryMaterialRead],
      });
    }
    if (url.includes("customer-materials")) {
      return Response.json({
        content: [{
          id: "mat", inventoryItemId: "item-id", itemCode: "MTR", itemName: "Meter",
          serialUnitId: "serial-id", serialNumber: "SN-100", quantity: "1",
          registrationSource: "FIELD_METER_INSTALL", registeredAt: "2026-08-01T00:00:00Z",
        }],
        totalElements: 1,
      });
    }
    if (url.endsWith("history") || url.includes("status-history")) return Response.json([]);
    return Response.json({ id: "conn", connectionNumber: "SC-A", status: "ACTIVE", organizationUnitId: "org" });
  });
  renderPage(<ConnectionDetailPage />);
  expect(await screen.findByText("MTR · Meter")).toBeInTheDocument();
  expect(screen.getByText("SN-100")).toBeInTheDocument();
  expect(screen.queryByText("item-id")).toBeNull();
  expect(screen.queryByText("serial-id")).toBeNull();
});

it("shows organization and service-area history labels on a connection", async () => {
  setDevTenantId("one");
  vi.stubGlobal("fetch", async (url: string) => {
    if (url.endsWith("permissions")) {
      return Response.json({
        tenantId: "one",
        permissionCodes: [Permission.connectionRead, Permission.connectionUpdate],
      });
    }
    if (url.includes("organization-assignment-history")) {
      return Response.json([{
        id: "org-h", organizationUnitId: "unit-id", organizationUnitName: "North Depot",
        effectiveFrom: "2026-01-01T00:00:00Z", effectiveUntil: null, assignmentReason: null,
      }]);
    }
    if (url.includes("service-area-assignment-history")) {
      return Response.json([{
        id: "area-h", serviceBoundaryId: "boundary-id", serviceBoundaryName: "River polygon",
        effectiveFrom: "2026-01-01T00:00:00Z", effectiveUntil: null, assignmentReason: null,
      }]);
    }
    if (url.endsWith("history") || url.includes("status-history") || url.includes("assignments/at")) {
      return Response.json(url.includes("assignments/at") ? {} : []);
    }
    return Response.json({ id: "conn", connectionNumber: "SC-A", status: "ACTIVE", organizationUnitId: "org" });
  });
  renderPage(<ConnectionDetailPage />);
  expect(await screen.findByText("North Depot")).toBeInTheDocument();
  expect(screen.getByText("River polygon")).toBeInTheDocument();
  expect(screen.queryByText("unit-id")).toBeNull();
  expect(screen.queryByText("boundary-id")).toBeNull();
});

it("shows issued part item codes in field evidence history", async () => {
  setDevTenantId("north");
  vi.stubGlobal("fetch", async (url: string) => {
    if (url.endsWith("/permissions")) {
      return Response.json({ tenantId: "north", permissionCodes: [Permission.maintenanceWorkOrderRead] });
    }
    if (url.endsWith("/evidence")) {
      return Response.json([{
        id: "ev", recordedAt: "2026-08-01T00:00:00Z", recordedBy: "tech",
        inspectionNotes: "Checked", photos: [],
        partsUsed: [{ id: "p", inventoryItemId: "item-id", itemCode: "GSK-01", itemName: "Gasket", quantity: "1", stockMovementId: "mv" }],
      }]);
    }
    if (url.endsWith("/status-history")) return Response.json([]);
    return Response.json({ id: "wo", status: "IN_PROGRESS" });
  });
  renderPage(<WorkOrder />);
  expect(await screen.findByText(/Issued 1 × GSK-01/)).toBeInTheDocument();
  expect(screen.queryByText(/item-id/)).toBeNull();
});

it("shows service boundary organization unit names", async () => {
  setDevTenantId("west");
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("/permissions")) {
      return Response.json({
        tenantId,
        permissionCodes: [Permission.gisAssetRead, Permission.gisBoundaryRead, Permission.organizationRead],
      });
    }
    if (url.endsWith("/organization-units")) return Response.json([{ id: "org", code: "E", name: "East", status: "ACTIVE" }]);
    if (url.includes("/map/features")) return Response.json({ minLat: 8, maxLat: 10, minLon: 37, maxLon: 39, points: [], clusters: [] });
    if (url.includes("service-boundaries")) {
      return Response.json({
        content: [{
          id: "b1", name: "East polygon", organizationUnitId: "org-id", organizationUnitName: "East Depot",
          boundaryGeojson: { type: "Polygon" }, createdAt: "2026-08-01T00:00:00Z",
        }],
        totalElements: 1, totalPages: 1,
      });
    }
    return Response.json({ content: [], totalElements: 0, totalPages: 0 });
  });
  renderPage(<Gis />);
  expect(await screen.findByText("East Depot")).toBeInTheDocument();
  expect(screen.getByText("East polygon")).toBeInTheDocument();
  expect(screen.queryByText("org-id")).toBeNull();
});
