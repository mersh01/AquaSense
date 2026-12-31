import DeviceDetailPage from "@/app/admin/devices/[deviceId]/page";
import DevicesAdminPage from "@/app/admin/devices/page";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({ useParams: () => ({ deviceId: "d" }) }));
afterEach(() => vi.unstubAllGlobals());

function setup(detail: boolean, ...permissions: string[]) {
  setDevTenantId("first");
  const device = { id: "d", serialNumber: "WX-875", externalDeviceId: "WX-1", status: "ACTIVE" };
  const credential = { id: "c", credentialType: "MQTT", createdAt: "2026-10-12T03:01:00Z", revokedAt: null };
  const failure = {
    id: "f", deviceId: "d", messageId: "reading-1", failureCode: "NEGATIVE_READING", replayStatus: "QUARANTINED",
    quarantinePayload: { measuredAt: "2026-09-10T10:11:12.345+03:00", readingValue: -4, readingUnit: "m3" },
  };
  const requests = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) return Response.json({ tenantId, permissionCodes: [Permission.deviceRead, ...permissions] });
    if (url.endsWith("device-models")) return Response.json(["M1", "M2"].map((id) => ({ id, manufacturer: "Co", modelName: id, protocol: "MQTT" })));
    if (url.endsWith("credentials")) return Response.json(init.method ? credential : [credential]);
    if (url.endsWith("devices/d")) return Response.json(device);
    if (url.includes("installations")) return Response.json([]);
    if (url.includes("ingestion-summary")) return new Response(null, { status: 403 });
    if (url.includes("ingestion-failures?")) return Response.json({ content: [failure], totalPages: 1, totalElements: 1 });
    if (url.endsWith("replay")) return Response.json({ readingId: "r", duplicate: false });
    if (url.endsWith("files")) return Response.json({ storageUri: "aquasense-file://file", originalFilename: "photo.png" });
    if (url.endsWith("manual-readings")) return Response.json({ id: "m", approvalStatus: "PENDING" });
    return Response.json({ content: url.includes("devices?") ? [device] : [], totalPages: 1, totalElements: 1 });
  });
  vi.stubGlobal("fetch", requests);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 60000, retry: false } } });
  render(<QueryClientProvider client={client}>{detail ? <DeviceDetailPage /> : <DevicesAdminPage />}</QueryClientProvider>);
  return { requests, user: userEvent.setup() };
}

it("changes registration model without reloading the registry or requesting unrelated connections", async () => {
  const { requests, user } = setup(false, Permission.deviceCreate);
  const model = await screen.findByLabelText("Device model");
  await user.selectOptions(model, "M2");
  expect(model).toHaveValue("M2");
  expect(requests.mock.calls.filter(([url]) => url.includes("devices?"))).toHaveLength(1);
  expect(requests.mock.calls.some(([url]) => url.includes("service-connections"))).toBe(false);
  expect(screen.queryByText("Provision")).toBeNull();
});

it("abandons provisioning when switching tenant", async () => {
  const { requests, user } = setup(false, Permission.deviceCredentialProvision);
  await user.click(await screen.findByText("Provision"));
  expect(screen.getByRole("dialog")).toBeInTheDocument();
  act(() => setDevTenantId("second"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(requests.mock.calls.some(([, init]) => init.method === "POST")).toBe(false);
});

it("isolates device readers from telemetry calls and credential mutations", async () => {
  const { requests } = setup(true);
  await screen.findByText("MQTT");
  expect(screen.queryByText("Revoke")).toBeNull();
  expect(requests.mock.calls.some(([url]) => url.includes("telemetry/"))).toBe(false);
});

it("retains the UTC timestamp during replay and isolates a failed summary", async () => {
  const { requests, user } = setup(true, Permission.telemetryRead, Permission.telemetryReplay);
  expect(await screen.findByText(/Failed to load ingestion summary/)).toBeInTheDocument();
  await user.click(await screen.findByRole("button", { name: "Correct & replay" }));
  expect(await screen.findByLabelText("Quarantined message")).toBeInTheDocument();
  expect(screen.queryByLabelText("Message ID (dedupe key)")).toBeNull();
  await user.type(await screen.findByLabelText("Corrected reading value"), "7");
  await user.click(screen.getByText("Submit replay"));
  await screen.findByText("Corrected message replayed.");
  const replay = requests.mock.calls.find(([url]) => url.endsWith("f/replay"))![1];
  expect(JSON.parse(String(replay.body))).toEqual({
    externalDeviceId: "WX-1", messageId: "reading-1-replay", readingUnit: "m3", readingValue: 7,
    measuredAt: "2026-09-10T07:11:12.345Z",
  });
});

it("requires evidence, then submits the uploaded tenant file URI", async () => {
  const { requests, user } = setup(true, Permission.telemetryManualSubmit, Permission.fileUpload);
  await user.type(await screen.findByLabelText("Reading value"), "0");
  await user.click(screen.getByText("Submit manual reading"));
  await screen.findByText("Upload evidence before submitting.");
  expect(requests.mock.calls.some(([, init]) => init.method === "POST")).toBe(false);
  await user.upload(screen.getByLabelText("Upload evidence photo or PDF"), new File(["photo"], "photo.png", { type: "image/png" }));
  await screen.findByText("photo.png");
  await user.click(screen.getByText("Submit manual reading"));
  await waitFor(() => expect(requests).toHaveBeenCalledWith("/api/backend/telemetry/manual-readings",
    expect.objectContaining({ method: "POST", body: expect.stringContaining("aquasense-file://file") })));
});
