import { ActiveTenantPicker } from "@/components/tenant/active-tenant-picker";
import { fetchMyTenants } from "@/lib/api/tenants";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactNode } from "react";
import { describe, expect, it, vi } from "vitest";

vi.mock("@/lib/api/tenants", () => ({
  fetchMyTenants: vi.fn(),
}));

const mockedFetchMyTenants = vi.mocked(fetchMyTenants);

function renderWithQuery(ui: ReactNode) {
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false } },
  });
  return render(<QueryClientProvider client={queryClient}>{ui}</QueryClientProvider>);
}

describe("ActiveTenantPicker", () => {
  it("renders tenant dropdown and auto-selects the first membership", async () => {
    mockedFetchMyTenants.mockResolvedValueOnce([
      {
        tenantId: "11111111-1111-1111-1111-111111111111",
        tenantName: "Addis Water",
        tenantCode: "AAWSA",
        membershipStatus: "ACTIVE",
      },
      {
        tenantId: "22222222-2222-2222-2222-222222222222",
        tenantName: "Adama Utility",
        tenantCode: "ADAMA",
        membershipStatus: "ACTIVE",
      },
    ]);

    renderWithQuery(<ActiveTenantPicker />);

    const select = await screen.findByLabelText("Active tenant");
    expect(select).toHaveValue("11111111-1111-1111-1111-111111111111");

    const user = userEvent.setup();
    await user.selectOptions(select, "22222222-2222-2222-2222-222222222222");
    expect(window.sessionStorage.getItem("aquasense.devTenantId")).toBe(
      "22222222-2222-2222-2222-222222222222",
    );
  });

  it("allows setting a manual tenant UUID when memberships are unavailable", async () => {
    mockedFetchMyTenants.mockRejectedValueOnce(new Error("No profile (500)"));

    renderWithQuery(<ActiveTenantPicker />);

    const trigger = await screen.findByRole("button", { name: /Set tenant/i });
    const user = userEvent.setup();
    await user.click(trigger);

    const input = screen.getByLabelText("Tenant UUID");
    await user.type(input, "33333333-3333-3333-3333-333333333333");
    await user.click(screen.getByRole("button", { name: "Apply tenant UUID" }));

    await waitFor(() =>
      expect(window.sessionStorage.getItem("aquasense.devTenantId")).toBe(
        "33333333-3333-3333-3333-333333333333",
      ),
    );
  });
});
