import { ApiError } from "@/lib/api/http";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { clearDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook, waitFor } from "@testing-library/react";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";

vi.mock("@/lib/api/permissions", () => ({
  fetchCurrentUserPermissions: vi.fn(),
}));

const mockedFetchPermissions = vi.mocked(fetchCurrentUserPermissions);

function createWrapper() {
  const queryClient = new QueryClient({
    defaultOptions: {
      queries: { retry: false },
    },
  });
  return function Wrapper({ children }: { children: ReactNode }) {
    return <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>;
  };
}

describe("useActiveTenantId", () => {
  it("syncs with sessionStorage and tenant change events", () => {
    const { result } = renderHook(() => useActiveTenantId());
    expect(result.current).toBeNull();

    act(() => {
      setDevTenantId("11111111-1111-1111-1111-111111111111");
    });
    expect(result.current).toBe("11111111-1111-1111-1111-111111111111");

    act(() => {
      clearDevTenantId();
    });
    expect(result.current).toBeNull();
  });
});

describe("useTenantPermissions", () => {
  it("denies permissions when no tenant is selected", () => {
    const { result } = renderHook(() => useTenantPermissions(null), {
      wrapper: createWrapper(),
    });
    expect(result.current.can(Permission.customerRead)).toBe(false);
    expect(result.current.canAny(Permission.customerRead, Permission.deviceRead)).toBe(false);
    expect(result.current.isLoading).toBe(false);
  });

  it("evaluates loaded permission codes strictly", async () => {
    mockedFetchPermissions.mockResolvedValueOnce({
      tenantId: "t-1",
      permissionCodes: [Permission.customerRead, Permission.billingInvoiceRead],
    });

    const { result } = renderHook(() => useTenantPermissions("t-1"), {
      wrapper: createWrapper(),
    });

    await waitFor(() => expect(result.current.permissionCodes).not.toBeNull());
    expect(result.current.can(Permission.customerRead)).toBe(true);
    expect(result.current.can(Permission.customerCreate)).toBe(false);
    expect(result.current.canAny(Permission.customerCreate, Permission.billingInvoiceRead)).toBe(true);
    expect(result.current.isFallback).toBe(false);
    expect(result.current.authDenied).toBe(false);
  });

  it("fails closed on 401/403 API responses", async () => {
    mockedFetchPermissions.mockRejectedValueOnce(new ApiError(403, "Forbidden (403)"));

    const { result } = renderHook(() => useTenantPermissions("t-2"), {
      wrapper: createWrapper(),
    });

    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(result.current.authDenied).toBe(true);
    expect(result.current.isFallback).toBe(false);
    expect(result.current.can(Permission.customerRead)).toBe(false);
  });

  it("uses non-auth dev fallback when dev basic-auth user has no DB profile", async () => {
    mockedFetchPermissions.mockRejectedValueOnce(
      new ApiError(500, "Authenticated user profile required (500)"),
    );

    const { result } = renderHook(() => useTenantPermissions("t-3"), {
      wrapper: createWrapper(),
    });

    await waitFor(() => expect(result.current.isError).toBe(true));
    expect(result.current.authDenied).toBe(false);
    expect(result.current.isFallback).toBe(true);
    expect(result.current.can(Permission.customerRead)).toBe(true);
  });
});
