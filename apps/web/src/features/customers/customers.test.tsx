import CustomersAdminPage from "@/app/admin/customers/page";
import CustomerDetailPage from "@/app/admin/customers/[customerId]/page";
import { customerImportCsvTemplate } from "@/lib/api/customers";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, render, screen, waitFor } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";

vi.mock("next/navigation", () => ({ useParams: () => ({ customerId: "customer" }) }));
afterEach(() => vi.unstubAllGlobals());

function setup(create: boolean, connections = false) {
  setDevTenantId("first");
  const requests = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) return Response.json({
      tenantId, permissionCodes: [
        Permission.customerRead, ...(create && tenantId === "first" ? [Permission.customerCreate] : []),
        ...(connections ? [Permission.connectionCreate] : []),
      ],
    });
    if (url.endsWith("import/csv")) return Response.json({
      submittedCount: 1, successCount: 1, errorCount: 0, errors: [], successes: [{ serviceConnectionId: null }],
    });
    if (url.endsWith("customers/import")) return Response.json({
      submittedCount: 1, successCount: 0, failedRowCount: 1, errorCount: 2, successes: [],
      errors: ["Customer number already exists", "Organization unit not found"].map((message) => ({
        rowIndex: 0, code: "VALIDATION", message,
      })),
    });
    if (init.method === "POST") return Response.json(JSON.parse(String(init.body)));
    return Response.json({ content: [], totalPages: 2, totalElements: 21 });
  });
  vi.stubGlobal("fetch", requests);
  const client = new QueryClient({ defaultOptions: { queries: { staleTime: 60000, retry: false } } });
  render(<QueryClientProvider client={client}><CustomersAdminPage /></QueryClientProvider>);
  return { requests, user: userEvent.setup() };
}

it("searches on submit, pages on the server and hides create controls for readers", async () => {
  const { user, requests } = setup(false);
  await screen.findByText("Next");
  expect(screen.queryByText("Register customer")).toBeNull();
  await user.type(screen.getByRole("searchbox"), "River");
  expect(requests.mock.calls.filter(([url]) => url.includes("customers?"))).toHaveLength(1);
  await user.click(screen.getByText("Search"));
  await user.click(await screen.findByText("Next"));
  await waitFor(() => expect(requests).toHaveBeenCalledWith("/api/backend/customers?page=1&size=20&q=River", expect.anything()));
});

it("validates registration and drops create access and form data when switching tenant", async () => {
  const { user, requests } = setup(true);
  await user.click(await screen.findByText("Register customer"));
  expect(await screen.findByText("Enter a full name")).toBeInTheDocument();
  await user.type(screen.getByLabelText("Customer number"), "001");
  await user.type(screen.getByLabelText("Full name"), "River");
  await user.click(screen.getByText("Register customer"));
  await screen.findByText("Registered River.");
  const write = requests.mock.calls.find(([, init]) => init.method === "POST")![1];
  expect(JSON.parse(String(write.body))).toEqual({ customerNumber: "001", customerType: "INDIVIDUAL", fullName: "River" });
  act(() => setDevTenantId("second"));
  await screen.findByText("No customers registered yet.");
  expect(screen.queryByText("Register customer")).toBeNull();
  expect(screen.queryByText("Registered River.")).toBeNull();
});

it("rejects empty JSON batches and sends CSV directly to import, not file storage", async () => {
  const { user, requests } = setup(true);
  await user.click(await screen.findByLabelText("Customer JSON"));
  await user.paste('{"rows":[]}');
  await user.click(screen.getByText("Run JSON import"));
  await screen.findByRole("alert");
  expect(requests.mock.calls.some(([, init]) => init.method === "POST")).toBe(false);
  const csv = "customerNumber,customerType,fullName\n1,INDIVIDUAL,River";
  const file = new File([csv], "batch.csv", { type: "text/csv" });
  Object.defineProperty(file, "text", { value: async () => csv });
  await user.upload(screen.getByLabelText("Import CSV on selection"), file);
  await screen.findByText(/1 succeeded/);
  expect(requests).toHaveBeenCalledWith("/api/backend/customers/import/csv", expect.objectContaining({ method: "POST", body: csv }));
});

const connectedBatch = JSON.stringify({ rows: [{
  customerNumber: "C1", customerType: "INDIVIDUAL", fullName: "River",
  connection: { connectionNumber: "SC1", organizationUnitId: "ba91c9bb-97d4-489a-a657-2448434f75f9", serviceType: "POTABLE_WATER" },
}] });

it("offers customer-only CSV and blocks connected JSON without connection creation access", async () => {
  const { user, requests } = setup(true);
  await screen.findByText(/customer-only imports/);
  expect(customerImportCsvTemplate(false)).not.toContain("connectionNumber");
  await user.click(screen.getByLabelText("Customer JSON"));
  await user.paste(connectedBatch);
  await user.click(screen.getByText("Run JSON import"));
  expect(await screen.findByRole("alert")).toHaveTextContent("Remove service connections");
  expect(requests.mock.calls.some(([, init]) => init.method === "POST")).toBe(false);
});

it("allows connected imports and reports one failed row for two validation errors", async () => {
  const { user, requests } = setup(true, true);
  await screen.findByText(/Each optional connection/);
  const template = customerImportCsvTemplate(true).trim().split("\n");
  expect(template[0]).toContain("connectionNumber");
  expect(template.map((row) => row.split(",").length)).toEqual([12, 12, 12]);
  await user.click(screen.getByLabelText("Customer JSON"));
  await user.paste(connectedBatch);
  await user.click(screen.getByText("Run JSON import"));
  await screen.findByText("Submitted 1: 0 succeeded, 1 failed.");
  expect(screen.getAllByText(/Row 1 \(VALIDATION\)/)).toHaveLength(2);
  expect(requests).toHaveBeenCalledWith("/api/backend/customers/import", expect.objectContaining({ method: "POST" }));
});

it("does not request connections or expose billing edits to a customer-only reader", async () => {
  setDevTenantId("first");
  const requests = vi.fn(async (url: string) => {
    if (url.endsWith("permissions")) return Response.json({ tenantId: "first", permissionCodes: [Permission.customerRead] });
    if (url.endsWith("accounts")) return Response.json([{ id: "a", accountNumber: "AC-1", status: "ACTIVE", billingCustomerClass: "RESIDENTIAL" }]);
    return Response.json({ id: "customer", fullName: "River", customerNumber: "C1", status: "ACTIVE" });
  });
  vi.stubGlobal("fetch", requests);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><CustomerDetailPage /></QueryClientProvider>);
  await screen.findByText("RESIDENTIAL");
  expect(screen.queryByRole("textbox")).toBeNull();
  expect(requests.mock.calls.some(([url]) => url.includes("service-connections"))).toBe(false);
});

it("keeps a single permission request when using the development fallback", async () => {
  setDevTenantId("first");
  const requests = vi.fn(async (url: string) => url.endsWith("permissions")
    ? Response.json({ detail: "Unavailable" }, { status: 500 })
    : url.includes("connection-registration-applications") ? Response.json([])
    : Response.json({ content: [], totalPages: 0, totalElements: 0 }));
  vi.stubGlobal("fetch", requests);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(<QueryClientProvider client={client}><CustomersAdminPage /></QueryClientProvider>);
  await screen.findByText("No customers registered yet.");
  expect(requests.mock.calls.filter(([url]) => url.endsWith("permissions"))).toHaveLength(1);
});
