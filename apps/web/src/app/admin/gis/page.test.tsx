import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import Gis from "./page";

vi.mock("@/components/gis/StreetMap", () => ({
  StreetMap: ({ points }: { points: { name: string }[] }) => (
    <div>{points.map((point) => point.name).join(", ")}</div>
  ),
}));

afterEach(() => vi.unstubAllGlobals());

function setup(manage = false) {
  setDevTenantId("west");
  const calls = vi.fn();
  const asset = { id: "a", geometryType: "POINT", name: "Meter 1", assetType: "METER", latitude: 9, longitude: 38 };
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    calls(url, tenantId, init.body && JSON.parse(String(init.body)));
    if (url.endsWith("/permissions")) return Response.json({ tenantId, permissionCodes: [
      Permission.gisAssetRead, Permission.organizationRead, ...(manage ? [Permission.gisAssetManage] : []),
    ] });
    if (url.endsWith("/organization-units")) return Response.json([{ id: "org", code: "E", name: "East", status: "ACTIVE" }]);
    if (url.includes("/map/features")) return Response.json({ minLat: 8, maxLat: 10, minLon: 37, maxLon: 39, points: [asset], clusters: [] });
    if (url.includes("location-history")) return Response.json({ content: [{ id: "h", changeKind: "INITIAL", notes: "Survey" }] });
    if (init.method === "PATCH") return Response.json(asset);
    return Response.json({ content: [asset], totalElements: 1, totalPages: 1 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}><Gis /></QueryClientProvider>);
  return { calls, user: userEvent.setup() };
}

it("scopes a validated bounding box to both lists and the map, without fetching restricted boundaries", async () => {
  const { calls, user } = setup();
  await screen.findByRole("region", { name: "Street map" });
  await user.selectOptions(screen.getByRole("combobox"), "org");
  await screen.findByRole("region", { name: "Street map" });
  await user.click(screen.getByText(/Bounding box/));
  const south = screen.getByLabelText("South latitude");
  fireEvent.change(south, { target: { value: "50" } });
  await user.click(screen.getByText("Filter points"));
  await screen.findByText("North must be above south.");
  fireEvent.change(south, { target: { value: "0" } });
  await user.click(screen.getByText("Filter points"));
  await waitFor(() => {
    for (const endpoint of ["gis/assets?", "gis/map/features?"]) {
      expect(calls.mock.calls.some(([url]) => url.includes(endpoint) && url.includes("minLat=0&") && url.includes("organizationUnitId=org"))).toBe(true);
    }
  });
  expect(calls.mock.calls.some(([url]) => url.includes("/service-boundaries"))).toBe(false);
  await screen.findByRole("region", { name: "Street map" });
  await user.click(await screen.findByRole("button", { name: "Meter 1" }));
  await screen.findByText("Survey");
  expect(screen.queryByText("Save correction")).toBeNull();
});

it("submits a numeric location correction for the selected asset", async () => {
  const { calls, user } = setup(true);
  await screen.findByRole("region", { name: "Street map" });
  await user.click(await screen.findByRole("button", { name: "Meter 1" }));
  const drawer = within(await screen.findByRole("dialog"));
  fireEvent.change(drawer.getByLabelText("Latitude"), { target: { value: "9.1" } });
  await user.type(drawer.getByLabelText("Notes"), "Field check");
  await user.click(drawer.getByText("Save correction"));
  await waitFor(() => expect(calls).toHaveBeenCalledWith("/api/backend/gis/assets/a/location", "west", {
    latitude: 9.1, longitude: 38, locationSource: "FIELD_SURVEY", changeKind: "CORRECTION", notes: "Field check",
  }));
});
