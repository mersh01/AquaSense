import { Statements, statementSchema } from "@/features/payments/statements";
import { setDevTenantId } from "@/lib/dev/tenant-session";
import { Permission } from "@/lib/permissions";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, expect, it, vi } from "vitest";
import InvoiceDetailPage from "../billing/invoices/[invoiceId]/page";
import PaymentDetailPage from "./[paymentId]/page";
import PaymentsPage from "./page";

vi.mock("next/navigation", () => ({ useParams: () => ({ invoiceId: "invoice", paymentId: "payment" }) }));

const payment = {
  id: "payment", customerId: "customer", providerReference: "receipt", amount: "200.00", status: "VERIFIED",
  currencyCode: "ETB", allocatedAmount: "100.00", unappliedAmount: "100.00", refundedAmount: "0.00",
  allocations: [{ invoiceId: "invoice", invoiceNumber: "INV-1", allocatedAmount: "100.00" }],
  refunds: [{ id: "refund", amount: "20.00", reason: "Duplicate", status: "PENDING",
    allocations: [{ invoiceId: "invoice", invoiceNumber: "INV-1", reversedAmount: "20.00" }] }],
};
const invoice = {
  id: "invoice", customerId: "customer", invoiceNumber: "INV-1", currencyCode: "ETB", status: "ISSUED",
  totalAmount: "999999999999999999.99", balanceDue: "999999999999999999.99", paidAmount: "0.00",
  items: [], adjustments: [],
};

function setup(page: React.ReactNode, permissionCodes: string[], failOnce = false) {
  setDevTenantId("utility");
  const writes = vi.fn();
  const reads = vi.fn();
  vi.stubGlobal("fetch", async (url: string, init: RequestInit) => {
    const tenantId = new Headers(init.headers).get("x-tenant-id");
    if (url.endsWith("permissions")) return Response.json({ tenantId, permissionCodes });
    if (init.method === "POST") {
      writes(url, tenantId, JSON.parse(String(init.body)));
      if (failOnce && writes.mock.calls.length === 1) return Response.json({ detail: "Unavailable" }, { status: 503 });
      return Response.json(payment);
    }
    reads(url, tenantId);
    if (url.endsWith("/invoice")) return Response.json(invoice);
    if (url.endsWith("/payment")) return Response.json(payment);
    if (url.endsWith("organization-units")) return Response.json([{ id: "unit", name: "North", code: "N", status: "ACTIVE" }]);
    if (url.includes("organization-breakdown")) return Response.json({ rows: [] });
    if (url.includes("aging")) return Response.json({
      totalOutstanding: "123.30", openInvoiceCount: 1, currencyCode: "ETB",
      buckets: { current: "123.30", days1To30: "0", days31To60: "0", days61To90: "0", daysOver90: "0" },
    });
    return Response.json({ content: [], page: 0, totalPages: 1, totalElements: 0 });
  });
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, staleTime: 30000 } } });
  render(<QueryClientProvider client={client}>{page}</QueryClientProvider>);
  return { user: userEvent.setup(), writes, reads };
}

afterEach(() => vi.unstubAllGlobals());

it("does not fetch payment data or show actions without read access", async () => {
  const { reads } = setup(<PaymentDetailPage />, [Permission.paymentRefund]);
  expect(await screen.findByText("Access unavailable")).toBeInTheDocument();
  expect(reads).not.toHaveBeenCalled();
  expect(screen.queryByText("Request refund")).toBeNull();
});

it("scopes aging and collections to a selected organization without offering statement imports to readers", async () => {
  const { user, reads } = setup(<PaymentsPage />, [Permission.paymentRead, Permission.organizationRead]);
  const selector = await screen.findByLabelText("Organization scope", {}, { timeout: 3000 });
  const north = await within(selector).findByRole("option", { name: /North/ }, { timeout: 3000 });
  await user.selectOptions(selector, north);
  await waitFor(() => expect(reads).toHaveBeenCalledWith("/api/backend/payments/receivables/aging?organizationUnitId=unit", "utility"));
  expect(reads).toHaveBeenCalledWith("/api/backend/payments/collections/summary?organizationUnitId=unit", "utility");
  expect(reads).toHaveBeenCalledWith("/api/backend/payments/receivables/aging/organization-breakdown?parentOrganizationUnitId=unit", "utility");
  expect(screen.queryByText("Import statement")).toBeNull();
  expect(screen.queryByText("Record payment")).toBeNull();
});

it("records exact invoice allocations only after confirmation and retains the idempotency key on retry", async () => {
  const { user, writes } = setup(<InvoiceDetailPage />, [Permission.billingInvoiceRead, Permission.paymentRecord], true);
  await user.type(await screen.findByLabelText("Reference"), "receipt");
  fireEvent.change(screen.getByLabelText("Payment amount"), { target: { value: "999999999999999999.98" } });
  await user.click(screen.getByText("Record payment"));
  const dialog = within(await screen.findByRole("dialog"));
  expect(writes).not.toHaveBeenCalled();
  await user.click(dialog.getByText("Confirm"));
  expect(await dialog.findByRole("alert")).toHaveTextContent("Unavailable");
  await user.click(dialog.getByText("Confirm"));
  await waitFor(() => expect(writes).toHaveBeenCalledTimes(2));
  expect(writes.mock.calls[0]).toEqual(writes.mock.calls[1]);
  expect(writes).toHaveBeenCalledWith("/api/backend/payments/manual", "utility", {
    providerReference: "receipt", amount: "999999999999999999.98", currencyCode: "ETB",
    customerId: "customer", allocations: [{ invoiceId: "invoice", allocatedAmount: "999999999999999999.98" }],
    idempotencyKey: expect.any(String),
  });
});

it("requires rejection notes for a pending refund and skips invoice reads for an approver", async () => {
  const { user, writes, reads } = setup(<PaymentDetailPage />, [Permission.paymentRead, Permission.paymentRefundApprove]);
  expect(await screen.findAllByText("INV-1")).not.toHaveLength(0);
  await user.click(await screen.findByText("Reject"));
  const dialog = within(screen.getByRole("dialog"));
  expect(dialog.getByText("Reject")).toBeDisabled();
  expect(reads.mock.calls).toEqual([["/api/backend/payments/payment", "utility"]]);
  await user.type(dialog.getByLabelText(/Rejection reason/), "  Not a duplicate  ");
  await user.click(dialog.getByText("Reject"));
  await waitFor(() => expect(writes).toHaveBeenCalledWith("/api/backend/payments/payment/refunds/refund/reject", "utility",
    { reason: "Not a duplicate" }));
});

it("reserves pending reversals and prevents a refund larger than the remaining allocation", async () => {
  const { user, writes } = setup(<PaymentDetailPage />, [Permission.paymentRead, Permission.paymentRefund]);
  await user.selectOptions(await screen.findByLabelText("Refund source"), "invoice");
  await user.type(screen.getByLabelText("Reversed allocation amount"), "80.01");
  await user.type(screen.getByLabelText("Total refund amount"), "80.01");
  await user.type(screen.getByLabelText("Refund reason"), "Correction");
  await user.click(screen.getByText("Request refund"));
  expect(await screen.findByText(/Reversal exceeds/)).toBeInTheDocument();
  expect(writes).not.toHaveBeenCalled();
  expect(screen.queryByRole("dialog")).toBeNull();
});

it("validates statement dates, positive decimal strings and timestamps before import", () => {
  const input = {
    provider: "MANUAL", statementReference: "REF", periodFrom: "2026-08-01", periodTo: "2026-08-31",
    lines: '[{"providerReference":"receipt","amount":"1.20","transactionAt":"2026-08-02T00:00:00Z"}]',
  };
  expect(statementSchema.parse(input).lines[0].amount).toBe("1.20");
  expect(statementSchema.safeParse({ ...input, periodTo: "2026-07-01" }).success).toBe(false);
  expect(statementSchema.safeParse({ ...input, lines: input.lines.replace('"1.20"', "1.20") }).success).toBe(false);
  expect(statementSchema.safeParse({ ...input, lines: input.lines.replace("1.20", "0.0001") }).success).toBe(false);
  expect(statementSchema.safeParse({ ...input, lines: input.lines.replace("{", '{"currencyCode":"12!",') }).success).toBe(false);
});

it("requests exact decimals and shows both currencies when the reference and amount agree", async () => {
  const line = { providerReference: "receipt", amount: "15.00", currencyCode: "USD", transactionAt: "2026-08-02T00:00:00Z" };
  const fetcher = vi.fn(async (url: string, init: RequestInit) => {
    const matched = url.endsWith("/match");
    return Response.json({
      id: "batch", provider: "MANUAL", statementReference: "FX-1", status: matched ? "PROCESSED" : "IMPORTED",
      lines: [{ ...line, matchStatus: matched ? "DISCREPANCY" : "PENDING", discrepancyType: matched ? "CURRENCY_MISMATCH" : null }],
      matchedCount: 0, discrepancyCount: matched ? 1 : 0, unmatchedInternalCount: matched ? 1 : 0,
      unmatchedInternalPayments: matched ? [{ paymentId: "payment", providerReference: "receipt", amount: "15.00", currencyCode: "ETB" }] : [],
    }, { headers: { "Content-Type": new Headers(init.headers).get("accept")!.split(",")[0] } });
  });
  vi.stubGlobal("fetch", fetcher);
  const user = userEvent.setup();
  render(<QueryClientProvider client={new QueryClient()}><Statements tenantId="utility" /></QueryClientProvider>);
  await user.type(screen.getByLabelText("Provider"), "MANUAL");
  await user.type(screen.getByLabelText("Statement reference"), "FX-1");
  fireEvent.change(screen.getByLabelText("Period start"), { target: { value: "2026-08-01" } });
  fireEvent.change(screen.getByLabelText("Period end"), { target: { value: "2026-08-31" } });
  fireEvent.change(screen.getByLabelText("Statement lines (JSON array)"), {
    target: { value: JSON.stringify([{ ...line, currencyCode: "usd" }]) },
  });
  await user.click(screen.getByText("Import statement"));
  await user.click(within(await screen.findByRole("dialog")).getByText("Confirm"));
  await user.click(await screen.findByText("Run matching"));
  await user.click(within(await screen.findByRole("dialog")).getByText("Confirm"));
  await screen.findByText("Currency mismatch");
  expect(screen.getByText("15.00 USD")).toBeInTheDocument();
  expect(screen.getByText("15.00 ETB")).toBeInTheDocument();
  const request = fetcher.mock.calls[0][1];
  expect(new Headers(request.headers).get("accept")).toContain("application/vnd.aquasense.decimal+json");
  expect(JSON.parse(String(request.body)).lines).toEqual([line]);
});
