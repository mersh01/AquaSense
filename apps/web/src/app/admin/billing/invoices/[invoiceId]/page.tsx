"use client";

import {
  cancelInvoice,
  approveInvoiceAdjustment,
  rejectInvoiceAdjustment,
  createInvoiceAdjustment,
  getInvoice,
  type InvoiceDetail,
} from "@/lib/api/billing";
import { recordManualPayment } from "@/lib/api/payments";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function InvoiceDetailPage() {
  const params = useParams();
  const invoiceId = typeof params.invoiceId === "string" ? params.invoiceId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [invoice, setInvoice] = useState<InvoiceDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [canCancel, setCanCancel] = useState(false);
  const [canAdjust, setCanAdjust] = useState(false);
  const [canApproveAdjustments, setCanApproveAdjustments] = useState(false);
  const [canRecordPayment, setCanRecordPayment] = useState(false);
  const [payReference, setPayReference] = useState("");
  const [payAmount, setPayAmount] = useState("");
  const [cancelReason, setCancelReason] = useState("");
  const [adjustType, setAdjustType] = useState<"CREDIT" | "DEBIT">("CREDIT");
  const [adjustAmount, setAdjustAmount] = useState("");
  const [adjustReason, setAdjustReason] = useState("");

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !invoiceId) {
      return;
    }
    void Promise.all([
      getInvoice(id, invoiceId),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(([detail, permissions]) => {
        setInvoice(detail);
        const codes = permissions?.permissionCodes ?? [];
        setCanCancel(
          permissions === null || hasPermission(codes, Permission.billingInvoiceCancel),
        );
        setCanAdjust(
          permissions === null || hasPermission(codes, Permission.billingInvoiceAdjust),
        );
        setCanApproveAdjustments(
          permissions === null || hasPermission(codes, Permission.billingInvoiceAdjustApprove),
        );
        setCanRecordPayment(
          permissions === null || hasPermission(codes, Permission.paymentRecord),
        );
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load invoice"),
      );
  }, [invoiceId]);

  return (
    <div className="space-y-6">
      <Link href="/admin/billing" className="text-sm text-sky-700 hover:underline">
        ← Billing
      </Link>
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {invoice ? (
        <>
          <div>
            <h1 className="text-2xl font-semibold text-slate-900">{invoice.invoiceNumber}</h1>
            <p className="text-sm text-slate-600">
              {invoice.status} · total {invoice.totalAmount} {invoice.currencyCode}
              {invoice.balanceDue != null ? (
                <>
                  {" "}
                  · balance due {invoice.balanceDue} {invoice.currencyCode}
                </>
              ) : null}
            </p>
          </div>
          <section className="rounded-md border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
            <p>
              <span className="font-medium">Period:</span>{" "}
              <span className="font-mono text-xs">{invoice.billingPeriodId}</span>
            </p>
            <p>
              <span className="font-medium">Connection:</span>{" "}
              <Link
                href={`/admin/connections/${invoice.serviceConnectionId}`}
                className="font-mono text-xs text-sky-800 hover:underline"
              >
                {invoice.serviceConnectionId}
              </Link>
            </p>
            <p>
              <span className="font-medium">Tariff:</span> {invoice.tariffName} ({invoice.tariffCode})
            </p>
            <p>
              <span className="font-medium">Billable consumption:</span> {invoice.billableConsumption}{" "}
              {invoice.consumptionUnit ?? ""}
            </p>
            {Number.parseFloat(invoice.taxAmount) > 0 ? (
              <p>
                <span className="font-medium">VAT ({invoice.vatRatePercent}%):</span> {invoice.taxAmount}{" "}
                {invoice.currencyCode}
              </p>
            ) : null}
            <p>
              <span className="font-medium">Measurement window:</span> {invoice.measuredFrom} →{" "}
              {invoice.measuredTo}
            </p>
            {invoice.replacesInvoiceId ? (
              <p>
                <span className="font-medium">Replaces invoice:</span>{" "}
                <Link
                  href={`/admin/billing/invoices/${invoice.replacesInvoiceId}`}
                  className="font-mono text-xs text-sky-800 hover:underline"
                >
                  {invoice.replacesInvoiceId}
                </Link>
              </p>
            ) : null}
            {invoice.cancellationReason ? (
              <p className="mt-2">
                <span className="font-medium">Cancellation:</span> {invoice.cancellationReason}
              </p>
            ) : null}
          </section>
          {canCancel && invoice.status === "ISSUED" && paidIsZero(invoice) && tenantId ? (
            <section className="rounded-md border border-red-200 bg-red-50 p-4">
              <h2 className="text-lg font-medium text-slate-800">Cancel invoice</h2>
              <form
                className="mt-2 flex flex-wrap items-end gap-2 text-sm"
                onSubmit={(event) => {
                  event.preventDefault();
                  void cancelInvoice(tenantId, invoiceId, cancelReason)
                    .then(setInvoice)
                    .catch((cancelError) =>
                      setError(
                        cancelError instanceof Error ? cancelError.message : "Cancel failed",
                      ),
                    );
                }}
              >
                <label className="flex min-w-[16rem] flex-1 flex-col gap-1">
                  Reason
                  <input
                    className="rounded border border-slate-300 px-2 py-1"
                    value={cancelReason}
                    onChange={(event) => setCancelReason(event.target.value)}
                    required
                    maxLength={500}
                  />
                </label>
                <button
                  type="submit"
                  className="rounded bg-red-700 px-3 py-1.5 text-white hover:bg-red-800"
                >
                  Cancel invoice
                </button>
              </form>
            </section>
          ) : null}
          {canRecordPayment && invoice.status === "ISSUED" && tenantId && balanceDuePositive(invoice) ? (
            <section className="rounded-md border border-emerald-200 bg-emerald-50 p-4">
              <h2 className="text-lg font-medium text-slate-800">Record manual payment</h2>
              <form
                className="mt-2 flex flex-wrap items-end gap-2 text-sm"
                onSubmit={(event) => {
                  event.preventDefault();
                  void recordManualPayment(tenantId, {
                    customerId: invoice.customerId,
                    amount: payAmount,
                    providerReference: payReference,
                    allocations: [
                      {
                        invoiceId,
                        allocatedAmount: payAmount,
                      },
                    ],
                  })
                    .then(() => getInvoice(tenantId, invoiceId))
                    .then(setInvoice)
                    .catch((payError) =>
                      setError(payError instanceof Error ? payError.message : "Payment failed"),
                    );
                }}
              >
                <label className="flex flex-col gap-1">
                  Reference
                  <input
                    className="rounded border border-slate-300 px-2 py-1"
                    value={payReference}
                    onChange={(event) => setPayReference(event.target.value)}
                    required
                    maxLength={200}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  Amount
                  <input
                    className="rounded border border-slate-300 px-2 py-1"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={payAmount}
                    onChange={(event) => setPayAmount(event.target.value)}
                    required
                  />
                </label>
                <button
                  type="submit"
                  className="rounded bg-emerald-800 px-3 py-1.5 text-white hover:bg-emerald-900"
                >
                  Record payment
                </button>
              </form>
            </section>
          ) : null}
          {canAdjust && invoice.status === "ISSUED" && tenantId ? (
            <section className="rounded-md border border-slate-200 bg-white p-4">
              <h2 className="text-lg font-medium text-slate-800">Credit / debit adjustment</h2>
              <form
                className="mt-2 flex flex-wrap items-end gap-2 text-sm"
                onSubmit={(event) => {
                  event.preventDefault();
                  void createInvoiceAdjustment(tenantId, invoiceId, {
                    adjustmentType: adjustType,
                    amount: adjustAmount,
                    reason: adjustReason,
                  })
                    .then(() => getInvoice(tenantId, invoiceId))
                    .then(setInvoice)
                    .catch((adjustError) =>
                      setError(
                        adjustError instanceof Error ? adjustError.message : "Adjustment failed",
                      ),
                    );
                }}
              >
                <label className="flex flex-col gap-1">
                  Type
                  <select
                    className="rounded border border-slate-300 px-2 py-1"
                    value={adjustType}
                    onChange={(event) =>
                      setAdjustType(event.target.value === "DEBIT" ? "DEBIT" : "CREDIT")
                    }
                  >
                    <option value="CREDIT">Credit (reduces balance)</option>
                    <option value="DEBIT">Debit (increases balance)</option>
                  </select>
                </label>
                <label className="flex flex-col gap-1">
                  Amount
                  <input
                    className="rounded border border-slate-300 px-2 py-1"
                    type="number"
                    min="0.01"
                    step="0.01"
                    value={adjustAmount}
                    onChange={(event) => setAdjustAmount(event.target.value)}
                    required
                  />
                </label>
                <label className="flex min-w-[16rem] flex-1 flex-col gap-1">
                  Reason
                  <input
                    className="rounded border border-slate-300 px-2 py-1"
                    value={adjustReason}
                    onChange={(event) => setAdjustReason(event.target.value)}
                    required
                    maxLength={500}
                  />
                </label>
                <button
                  type="submit"
                  className="rounded bg-slate-800 px-3 py-1.5 text-white hover:bg-slate-900"
                >
                  Apply adjustment
                </button>
              </form>
            </section>
          ) : null}
          {invoice.adjustments?.length ? (
            <section>
              <h2 className="text-lg font-medium text-slate-800">Adjustments</h2>
              <table className="mt-2 w-full border-collapse text-sm">
                <thead>
                  <tr className="border-b border-slate-200 text-left text-slate-600">
                    <th className="py-2 pr-2">When</th>
                    <th className="py-2 pr-2">Type</th>
                    <th className="py-2 pr-2">Amount</th>
                    <th className="py-2 pr-2">Reason</th>
                    <th className="py-2 pr-2">Status</th>
                    <th className="py-2 pr-2" />
                  </tr>
                </thead>
                <tbody>
                  {invoice.adjustments.map((row) => (
                    <tr key={row.id} className="border-b border-slate-100">
                      <td className="py-2 pr-2 text-xs text-slate-500">{row.createdAt}</td>
                      <td className="py-2 pr-2">{row.adjustmentType}</td>
                      <td className="py-2 pr-2">{row.amount}</td>
                      <td className="py-2 pr-2">{row.reason}</td>
                      <td className="py-2 pr-2">{row.status}</td>
                      <td className="py-2 pr-2">
                        {canApproveAdjustments &&
                        row.status === "PENDING" &&
                        tenantId &&
                        invoiceId ? (
                          <span className="flex gap-2">
                            <button
                              type="button"
                              className="text-sky-800 hover:underline"
                              onClick={() =>
                                void approveInvoiceAdjustment(tenantId, invoiceId, row.id)
                                  .then(() => getInvoice(tenantId, invoiceId))
                                  .then(setInvoice)
                                  .catch((approveError) =>
                                    setError(
                                      approveError instanceof Error
                                        ? approveError.message
                                        : "Approval failed",
                                    ),
                                  )
                              }
                            >
                              Approve
                            </button>
                            <button
                              type="button"
                              className="text-rose-800 hover:underline"
                              onClick={() => {
                                const reason = window.prompt("Rejection reason (required):");
                                if (!reason?.trim()) {
                                  return;
                                }
                                void rejectInvoiceAdjustment(
                                  tenantId,
                                  invoiceId,
                                  row.id,
                                  reason.trim(),
                                )
                                  .then(() => getInvoice(tenantId, invoiceId))
                                  .then(setInvoice)
                                  .catch((rejectError) =>
                                    setError(
                                      rejectError instanceof Error
                                        ? rejectError.message
                                        : "Rejection failed",
                                    ),
                                  );
                              }}
                            >
                              Reject
                            </button>
                          </span>
                        ) : null}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          ) : null}
          <section>
            <h2 className="text-lg font-medium text-slate-800">Line items</h2>
            <table className="mt-2 w-full border-collapse text-sm">
              <thead>
                <tr className="border-b border-slate-200 text-left text-slate-600">
                  <th className="py-2 pr-2">#</th>
                  <th className="py-2 pr-2">Description</th>
                  <th className="py-2 pr-2">Amount</th>
                </tr>
              </thead>
              <tbody>
                {invoice.items.map((item) => (
                  <tr key={item.id} className="border-b border-slate-100">
                    <td className="py-2 pr-2">{item.lineNumber}</td>
                    <td className="py-2 pr-2">{item.description}</td>
                    <td className="py-2 pr-2">{item.amount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        </>
      ) : null}
    </div>
  );
}

function paidIsZero(invoice: InvoiceDetail): boolean {
  const paid = Number.parseFloat(invoice.paidAmount);
  return Number.isFinite(paid) && paid <= 0;
}

function balanceDuePositive(invoice: InvoiceDetail): boolean {
  const balance = Number.parseFloat(invoice.balanceDue);
  return Number.isFinite(balance) && balance > 0;
}