import { parseFinancialJson } from "@/lib/api/financial";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import BillingAdminPage from "./page";

const plan = "11111111-1111-4111-8111-111111111111";
const connection = "22222222-2222-4222-8222-222222222222";
const period = "33333333-3333-4333-8333-333333333333";

function setup(permissionCodes: string[], status = "OPEN") {
  setDevTenantId("utility");
  const posts = vi.fn();
  const reads = vi.fn();
  const fetcher = vi.fn(async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) return Response.json({ tenantId, permissionCodes });
    if (init.method === "POST") {
      posts(url, tenantId, JSON.parse(String(init.body)));
      return Response.json({ id: "job", status: "PENDING", plan: { code: "W", name: "Water" } });
    }
    reads(url, tenantId);
    if (url.includes("charge-preview")) return Response.json({ tariffName: "Water", totalAmount: "47.90" });
    if (url.includes("bulk-issuance-jobs") && url.includes("/results")) {
      return Response.json({ content: [{ id: "r1", serviceConnectionId: connection, connectionNumber: "SC-1", resultStatus: "ISSUED", invoiceNumber: "INV-9" }], page: 0, size: 50, totalElements: 1, totalPages: 1 });
    }
    if (url.includes("bulk-issuance-jobs")) return Response.json({ id: "job", status: "COMPLETED", issuedCount: 2, skippedCount: 1, failedCount: 0 });
    if (url.includes("exceptions")) return Response.json({ exceptions: [], totalPages: 1, scannedConnections: 0 });
    const content = url.includes("billing-periods") ? [{ id: period, status, name: "August" }] :
      url.includes("tariff-plans") ? [{ id: plan, status: "ACTIVE", name: "Water", code: "W" }] :
      url.includes("service-connections") ? [{ id: connection, connectionNumber: "SC-1", status: "ACTIVE" }] : [];
    return Response.json({ content, page: 0, totalPages: 1, totalElements: content.length });
  });
  vi.stubGlobal("fetch", fetcher);
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}><BillingAdminPage /></QueryClientProvider>);
  return { user: userEvent.setup(), posts, reads };
}

afterEach(() => vi.unstubAllGlobals());

it("preserves exact numeric tokens, decimal strings, escaped descriptions and numeric paging", () => {
  const text = String.raw`{"page":2,"items":[{"amount":999999999999999999.99,"unitPrice":0.000123,"description":"\"amount\":25"}],"totalAmount":"25.00","difference":-1.10}`;
  expect(parseFinancialJson(text)).toEqual({
    page: 2, items: [{ amount: "999999999999999999.99", unitPrice: "0.000123", description: '"amount":25' }],
    totalAmount: "25.00", difference: "-1.10",
  });
});

it("never calls restricted tariff or closed-period exception endpoints for an invoice reader", async () => {
  const { reads } = setup([Permission.billingPeriodRead, Permission.billingInvoiceRead, Permission.billingPreviewRead], "CLOSED");
  expect(await screen.findByText("No invoices found.")).toBeInTheDocument();
  expect(reads.mock.calls.map(([url]) => url)).toEqual([
    "/api/backend/billing-periods?page=0&size=20", `/api/backend/billing/invoices?page=0&size=20&billingPeriodId=${period}`,
  ]);
  expect(screen.queryByRole("button", { name: "Issue invoice" })).toBeNull();
});

it("previews a charge without issuing, abandons confirmation on tenant change, and polls an asynchronous job", async () => {
  const { user, reads, posts } = setup([Permission.billingPeriodRead, Permission.billingInvoiceRead,
    Permission.billingPreviewRead, Permission.billingInvoiceIssue, Permission.tariffRead, Permission.connectionRead]);
  await user.click(await screen.findByText("Select active tariff"));
  await user.click(await screen.findByText("W · Water"));
  await user.click(await screen.findByText("Select a connection"));
  await user.click(await screen.findByText("SC-1"));
  await user.click(screen.getByRole("button", { name: "Preview charge" }));
  expect(await screen.findByText("Total 47.90")).toBeInTheDocument();
  expect(reads).toHaveBeenCalledWith(`/api/backend/billing/charge-preview?billingPeriodId=${period}&tariffPlanId=${plan}&serviceConnectionId=${connection}`, "utility");
  await user.click(screen.getByText("Issue invoice"));
  expect(screen.getByRole("dialog")).toBeInTheDocument();
  act(() => setDevTenantId("another"));
  expect(screen.queryByRole("dialog")).toBeNull();
  expect(posts).not.toHaveBeenCalled();
  await user.click(await screen.findByText("Select active tariff"));
  await user.click(await screen.findByText("W · Water"));
  await user.click(screen.getByText("Run full bulk job"));
  await user.click(within(screen.getByRole("dialog")).getByText("Confirm"));
  await waitFor(() => expect(posts).toHaveBeenCalledWith("/api/backend/billing/bulk-issuance-jobs", "another",
    { asyncJob: true, billingPeriodId: period, tariffPlanId: plan, maxConnections: 500, pageSize: 50 }));
  expect(await screen.findByText("COMPLETED")).toBeInTheDocument();
  expect(await screen.findByText("SC-1")).toBeInTheDocument();
  expect(screen.getByText("INV-9")).toBeInTheDocument();
  expect(posts).toHaveBeenCalledTimes(1);
});

it("sends the selected effective date and six-place unit price unchanged", async () => {
  const { user, posts } = setup([Permission.tariffManage]);
  await user.type(await screen.findByLabelText("Tariff name"), "Water");
  await user.type(screen.getByLabelText("Code"), "W");
  fireEvent.change(screen.getByLabelText("Effective from (UTC date)"), { target: { value: "2027-05-01" } });
  await user.type(screen.getByLabelText("Unit price"), "12345678901234.123456");
  await user.click(screen.getByText("Create tariff"));
  await user.click(await screen.findByText("Confirm"));
  expect(posts).toHaveBeenCalledWith("/api/backend/tariff-plans", "utility", {
    name: "Water", code: "W", fixedCharge: "0", unitPrice: "12345678901234.123456", effectiveFrom: "2027-05-01T00:00:00Z",
  });
});
