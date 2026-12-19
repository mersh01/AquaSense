import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import TenantSettingsPage from "./page";

const general = { billingVatRatePercent: 10, customPreference: "keep", paymentRefundsRequireApproval: "false" };
function setup(permissionCodes: string[], mismatch = false, protectedGeneral = false) {
  setDevTenantId("water");
  const patch = vi.fn();
  const fetch = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("/permissions")) return Response.json({ tenantId, permissionCodes });
    const settings = {
      general: protectedGeneral ? { ...general, paymentSandboxCallbackSecret: "configured" } : general,
      organization: { maxHierarchyDepth: 6, custom: true },
      quotas: { maxCustomers: 100 },
    };
    if (init.method === "PATCH") {
      const payload = JSON.parse(String(init.body));
      patch(tenantId, url, payload);
      return Response.json({ tenantId, settings: {
        ...settings,
        general: { ...settings.general, ...payload.settings.general },
        organization: { ...settings.organization, ...payload.settings.organization },
      } });
    }
    return Response.json({ tenantId: mismatch ? "different" : tenantId, settings });
  });
  vi.stubGlobal("fetch", fetch);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 15000, retry: false } } });
  render(<QueryClientProvider client={client}><TenantSettingsPage /></QueryClientProvider>);
  return { fetch, patch, client, user: userEvent.setup() };
}
afterEach(() => vi.unstubAllGlobals());

it("requires read permission before requesting settings", async () => {
  const { fetch } = setup([Permission.tenantSettingsManage]);
  expect(await screen.findByText("Access unavailable")).toBeInTheDocument();
  expect(fetch).toHaveBeenCalledTimes(1);
});

it("keeps the entire form read-only without manage permission", async () => {
  const { patch, user } = setup([Permission.tenantSettingsRead]);
  const submit = await screen.findByRole("button", { name: "Read-only" });
  expect(submit).toBeDisabled();
  expect(screen.getByLabelText("Billing VAT Rate (%)")).toBeDisabled();
  await user.click(submit);
  expect(patch).not.toHaveBeenCalled();
});

it("sends only edited fields and caches the merged settings without refetching", async () => {
  const { user, patch, fetch, client } = setup([Permission.tenantSettingsRead, Permission.tenantSettingsManage]);
  const input = await screen.findByLabelText("Billing VAT Rate (%)");
  expect(screen.getByLabelText(/Payment Refunds/)).not.toBeChecked();
  const submit = screen.getByText("Save Settings");
  fireEvent.change(input, { target: { value: "101" } });
  await user.click(submit);
  expect(patch).not.toHaveBeenCalled();
  fireEvent.change(input, { target: { value: "12.5" } });
  await user.click(submit);
  expect(await screen.findByText("Tenant settings saved.")).toBeInTheDocument();
  expect(patch).toHaveBeenCalledWith("water", "/api/backend/tenant/settings", {
    settings: { general: { billingVatRatePercent: 12.5 } },
  });
  expect(client.getQueryData(["tenant-settings", "water"])).toMatchObject({
    settings: { general: { ...general, billingVatRatePercent: 12.5 }, quotas: { maxCustomers: 100 } },
  });
  expect(fetch).toHaveBeenCalledTimes(3);
  act(() => setDevTenantId("other"));
  expect(screen.queryByText("Tenant settings saved.")).toBeNull();
  expect(await screen.findByLabelText("Billing VAT Rate (%)")).toHaveValue(10);
});

it("refuses to populate a form for a different utility", async () => {
  setup([Permission.tenantSettingsRead, Permission.tenantSettingsManage], true);
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load tenant settings");
  expect(screen.queryByText("Save Settings")).toBeNull();
});

it("never caches or resubmits protected callback settings when editing hierarchy depth", async () => {
  const { client, patch, user } = setup([Permission.tenantSettingsRead, Permission.tenantSettingsManage], false, true);
  expect(await screen.findByLabelText("Billing VAT Rate (%)")).toBeDisabled();
  expect(client.getQueryData(["tenant-settings", "water"])).not.toHaveProperty("settings.general.paymentSandboxCallbackSecret");
  const depth = screen.getByLabelText("Max Organization Hierarchy Depth");
  fireEvent.change(depth, { target: { value: "8" } });
  await user.click(screen.getByText("Save Settings"));
  expect(await screen.findByText("Tenant settings saved.")).toBeInTheDocument();
  expect(patch).toHaveBeenCalledWith("water", "/api/backend/tenant/settings", {
    settings: { organization: { maxHierarchyDepth: 8 } },
  });
});
