import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import OrganizationAdminPage from "./page";

const levels = [
  { id: "l1", depth: 1, code: "AREA", name: "Area" },
  { id: "l2", depth: 2, code: "OFFICE", name: "Office" },
];
const units = [
  { id: "a", code: "A", name: "North", levelId: "l1", parentId: null, status: "ACTIVE" },
  { id: "b", code: "B", name: "South", levelId: "l1", parentId: null, status: "ACTIVE" },
  { id: "c", code: "C", name: "Central", levelId: "l2", parentId: "a", status: "ACTIVE", description: "Field team" },
];

function setup(manage: boolean) {
  setDevTenantId("utility");
  const writes = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (init.method) {
      writes(url, init.method, tenantId, JSON.parse(String(init.body)));
      return Response.json(units[2]);
    }
    if (url.endsWith("permissions")) {
      const permissionCodes: string[] = [Permission.organizationRead];
      if (manage) permissionCodes.push(Permission.organizationManage);
      return Response.json({ tenantId, permissionCodes });
    }
    return Response.json(url.endsWith("organization-levels") ? levels : units);
  });
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 15000 } } });
  render(<QueryClientProvider client={client}><OrganizationAdminPage /></QueryClientProvider>);
  return { writes, user: userEvent.setup() };
}

afterEach(() => vi.unstubAllGlobals());

it("does not expose a second tenant input or management actions to a reader", async () => {
  setup(false);
  expect(await screen.findByText("Central")).toBeInTheDocument();
  expect(screen.queryByLabelText("Active tenant ID")).toBeNull();
  expect(screen.queryByText("Add level")).toBeNull();
  expect(screen.queryByText("Deactivate")).toBeNull();
});

it("offers only other parents at the correct depth and confirms a move before POST", async () => {
  const { user, writes } = setup(true);
  await user.click(await screen.findByText("Move"));
  const picker = screen.getByLabelText("New parent unit");
  expect(within(picker).getAllByRole("option")).toHaveLength(2);
  await user.selectOptions(picker, "b");
  expect(writes).not.toHaveBeenCalled();
  await user.click(screen.getByRole("button", { name: "Move unit" }));
  await waitFor(() => expect(writes).toHaveBeenCalledWith(
    "/api/backend/organization-units/c/move", "POST", "utility", { newParentId: "b" },
  ));
});

it("abandons a pending change on a tenant switch and preserves unit metadata on deactivation", async () => {
  const { user, writes } = setup(true);
  await user.click((await screen.findAllByText("Deactivate"))[2]);
  act(() => setDevTenantId("another"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(writes).not.toHaveBeenCalled();
  await user.click((await screen.findAllByText("Deactivate"))[2]);
  await user.click(screen.getByText("Confirm"));
  await waitFor(() => expect(writes).toHaveBeenCalledWith(
    "/api/backend/organization-units/c", "PATCH", "another",
    { name: "Central", description: "Field team", status: "INACTIVE" },
  ));
});
