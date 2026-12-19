import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import RolesAndUsersPage from "./page";

function setup(permissionCodes: string[], failPermissions = false) {
  setDevTenantId("water");
  const writes = vi.fn();
  const fetch = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (init.method) {
      writes(url, tenantId, init.method, init.body && JSON.parse(String(init.body)));
      return Response.json({ id: "created" });
    }
    switch (url.slice("/api/backend/".length)) {
      case "users/me/permissions": return Response.json({ tenantId, permissionCodes });
      case "roles": return Response.json([{ id: "r", name: "Inspector", code: "INSP", status: "ACTIVE" }]);
      case "tenant/members": return Response.json([{ id: "u", fullName: "Ana", email: "ana@example.com" }]);
      case "permissions": return Response.json([{ module: "Roles", code: Permission.roleRead }]);
      case "roles/r/permissions": return failPermissions
        ? Response.json({ detail: "Unavailable" }, { status: 503 }) : Response.json([Permission.roleRead]);
      case "user-roles": return Response.json([]);
      case "organization-units": return Response.json([{ id: "n", name: "North", code: "N", status: "ACTIVE" }]);
      default: throw new Error(`Unexpected request: ${url}`);
    }
  });
  vi.stubGlobal("fetch", fetch);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 15000, retry: false } } });
  render(<QueryClientProvider client={client}><RolesAndUsersPage /></QueryClientProvider>);
  return { writes, fetch, user: userEvent.setup() };
}
afterEach(() => vi.unstubAllGlobals());

it("makes no role or directory requests without role read permission", async () => {
  const { fetch } = setup([]);
  expect(await screen.findByText("Access unavailable")).toBeInTheDocument();
  expect(fetch).toHaveBeenCalledTimes(1);
});

it("allows inspection only, without querying organization units", async () => {
  const { fetch, user } = setup([Permission.roleRead]);
  await user.click(await screen.findByText("View"));
  const permission = await screen.findByRole("checkbox");
  expect(permission).toBeChecked();
  expect(permission).toBeDisabled();
  expect(screen.queryByText("Save Permissions")).toBeNull();
  expect(screen.queryByText("New Role")).toBeNull();
  expect(fetch.mock.calls.some(([url]) => url.endsWith("organization-units"))).toBe(false);
});

it("does not allow replacing permissions after a failed load", async () => {
  const { user } = setup([Permission.roleRead, Permission.roleManage], true);
  await user.click(await screen.findByText("Manage"));
  expect(await screen.findByRole("alert")).toHaveTextContent("Could not load role permissions");
  expect(screen.queryByText("Save Permissions")).toBeNull();
});

it("loads visible units on demand and submits the backend's single-unit scope", async () => {
  const { user, fetch, writes } = setup([Permission.roleRead, Permission.roleManage, Permission.organizationRead]);
  await user.click(await screen.findByText("Assign Role"));
  const drawer = within(screen.getByRole("dialog"));
  await user.click(drawer.getByText("Select a member"));
  await user.click(drawer.getByText("Ana"));
  await user.click(drawer.getByText("Select a role"));
  await user.click(drawer.getByText("Inspector"));
  expect(fetch.mock.calls.some(([url]) => url.endsWith("organization-units"))).toBe(false);
  await user.selectOptions(drawer.getByLabelText("Access Scope"), "ORGANIZATION_UNIT");
  await user.click(drawer.getByText("Assign Role"));
  expect(await drawer.findByText("Select an organization unit")).toBeInTheDocument();
  expect(writes).not.toHaveBeenCalled();
  await user.click(drawer.getByText("Select a unit"));
  await user.click(drawer.getByText("N — North"));
  await user.click(drawer.getByText("Assign Role"));
  await waitFor(() => expect(writes).toHaveBeenCalledWith("/api/backend/user-roles", "water", "POST", {
    userId: "u", roleId: "r", organizationUnitId: "n", accessScope: "ORGANIZATION_UNIT", validUntil: null,
  }));
});

it("discards a validation failure and unfinished role on tenant change", async () => {
  const { user, writes } = setup([Permission.roleRead, Permission.roleManage]);
  await user.click(await screen.findByText("New Role"));
  await user.type(screen.getByLabelText("Role name"), "Lead");
  await user.type(screen.getByLabelText("Role code"), "bad code");
  await user.click(screen.getByText("Create Role"));
  expect(await screen.findByText(/Use letters/)).toBeInTheDocument();
  act(() => setDevTenantId("other"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(writes).not.toHaveBeenCalled();
  expect(await screen.findByText("New Role")).toBeInTheDocument();
});
