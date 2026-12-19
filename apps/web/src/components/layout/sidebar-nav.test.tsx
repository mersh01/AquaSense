import { SidebarNav } from "@/components/layout/sidebar-nav";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({
  usePathname: () => "/admin/customers",
}));

vi.mock("@/lib/hooks/use-tenant", () => ({
  useActiveTenantId: vi.fn(),
  useTenantPermissions: vi.fn(),
}));

vi.mock("@/lib/hooks/use-session-roles", () => ({
  useIsPlatformOperator: vi.fn(() => false),
  useHasPortalAccess: vi.fn(() => false),
}));

const mockedUseActiveTenantId = vi.mocked(useActiveTenantId);
const mockedUseTenantPermissions = vi.mocked(useTenantPermissions);

describe("SidebarNav", () => {
  it("includes specialist modules for request-only, schedule-only and tariff readers", () => {
    const codes: string[] = [Permission.portalRequestSelfRead, Permission.maintenanceScheduleRead, Permission.tariffRead];
    mockedUseActiveTenantId.mockReturnValue("tenant-1");
    mockedUseTenantPermissions.mockReturnValue({
      permissionCodes: codes, isLoading: false, isError: false, isFallback: false, authDenied: false, error: null,
      can: (code) => codes.includes(code),
      canAny: (...permissions) => permissions.some((code) => codes.includes(code)),
    });
    render(<SidebarNav />);
    for (const name of ["Customer Portal", "Maintenance", "Billing & Tariffs"]) {
      expect(screen.getByRole("link", { name })).toBeInTheDocument();
    }
    expect(screen.queryByRole("link", { name: "Platform Tenants" })).toBeNull();
  });

  it("shows only permitted navigation items once permissions load", () => {
    mockedUseActiveTenantId.mockReturnValue("tenant-1");
    mockedUseTenantPermissions.mockReturnValue({
      permissionCodes: [Permission.customerRead, Permission.billingInvoiceRead],
      isLoading: false,
      isError: false,
      isFallback: false,
      authDenied: false,
      error: null,
      can: (code) =>
        code === Permission.customerRead || code === Permission.billingInvoiceRead,
      canAny: (...codes) =>
        codes.some(
          (code) =>
            code === Permission.customerRead || code === Permission.billingInvoiceRead,
        ),
    });

    render(<SidebarNav />);

    expect(screen.getByRole("link", { name: "Customers" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Billing & Tariffs" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Payments & Ledger" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Roles & Users" })).not.toBeInTheDocument();
  });

  it("hides permission-gated links while permissions are loading", () => {
    mockedUseActiveTenantId.mockReturnValue("tenant-1");
    mockedUseTenantPermissions.mockReturnValue({
      permissionCodes: null,
      isLoading: true,
      isError: false,
      isFallback: false,
      authDenied: false,
      error: null,
      can: () => false,
      canAny: () => false,
    });

    render(<SidebarNav />);
    expect(screen.getByRole("link", { name: "Dashboard" })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Customers" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Roles & Users" })).not.toBeInTheDocument();
  });
});
