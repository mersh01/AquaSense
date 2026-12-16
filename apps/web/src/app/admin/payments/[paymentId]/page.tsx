"use client";

import { listInvoices, type InvoiceSummary } from "@/lib/api/billing";
import { allocatePayment, getPayment, refundPayment, type PaymentDetail } from "@/lib/api/payments";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function PaymentDetailPage() {
  const params = useParams();
  const paymentId = typeof params.paymentId === "string" ? params.paymentId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [payment, setPayment] = useState<PaymentDetail | null>(null);
  const [openInvoices, setOpenInvoices] = useState<InvoiceSummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [canAllocate, setCanAllocate] = useState(false);
  const [canRefund, setCanRefund] = useState(false);
  const [refundReason, setRefundReason] = useState("");
  const [refundAmount, setRefundAmount] = useState("");
  const [invoiceId, setInvoiceId] = useState("");
  const [allocateAmount, setAllocateAmount] = useState("");
  const [submitting, setSubmitting] = useState(false);

  const reload = async (id: string, pid: string) => {
    const detail = await getPayment(id, pid);
    setPayment(detail);
    const invoices = await listInvoices(id, { customerId: detail.customerId, size: 50 });
    setOpenInvoices(invoices.content.filter((row) => row.status === "ISSUED"));
  };

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !paymentId) {
      return;
    }
    void Promise.all([
      reload(id, paymentId),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(([, permissions]) => {
        const codes = permissions?.permissionCodes ?? [];
        setCanAllocate(permissions === null || hasPermission(codes, Permission.paymentRecord));
        setCanRefund(permissions === null || hasPermission(codes, Permission.paymentRefund));
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load payment"),
      );
  }, [paymentId]);

  const unapplied = payment ? Number.parseFloat(payment.unappliedAmount) : 0;

  return (
    <div className="space-y-6">
      <Link href="/admin/payments" className="text-sm text-sky-700 hover:underline">
        ← Payments
      </Link>
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {payment ? (
        <>
          <div>
            <h1 className="text-2xl font-semibold text-slate-900">Payment</h1>
            <p className="font-mono text-sm text-slate-600">{payment.providerReference}</p>
            <p className="text-sm text-slate-600">
              {payment.status} · {payment.amount} {payment.currencyCode} · allocated {payment.allocatedAmount}{" "}
              · unapplied {payment.unappliedAmount} · refunded {payment.refundedAmount}
            </p>
          </div>
          <section className="rounded-md border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
            <p>
              <span className="font-medium">Customer:</span>{" "}
              <span className="font-mono text-xs">{payment.customerId}</span>
            </p>
            <p>
              <span className="font-medium">Received:</span> {payment.receivedAt}
            </p>
            <p>
              <span className="font-medium">Verified:</span> {payment.verifiedAt ?? "—"}
            </p>
          </section>
          <section className="space-y-2">
            <h2 className="text-lg font-medium text-slate-900">Allocations</h2>
            {payment.allocations.length === 0 ? (
              <p className="text-sm text-slate-600">No invoice allocations yet.</p>
            ) : (
              <ul className="space-y-1 text-sm">
                {payment.allocations.map((row) => (
                  <li key={row.id}>
                    <Link
                      href={`/admin/billing/invoices/${row.invoiceId}`}
                      className="font-mono text-xs text-sky-800 hover:underline"
                    >
                      {row.invoiceId}
                    </Link>{" "}
                    · {row.allocatedAmount} · {row.createdAt}
                  </li>
                ))}
              </ul>
            )}
          </section>
          {canRefund &&
          payment.status !== "REFUNDED" &&
          Number.parseFloat(payment.unappliedAmount) > 0 ? (
            <section className="space-y-3 rounded-md border border-rose-200 p-4">
              <h2 className="text-lg font-medium text-slate-900">Refund unapplied balance</h2>
              <p className="text-sm text-slate-600">
                Refund up to {payment.unappliedAmount} {payment.currencyCode} without reversing invoice allocations.
              </p>
              <form
                className="flex flex-col gap-3 sm:max-w-md"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (!tenantId) {
                    return;
                  }
                  setSubmitting(true);
                  setError(null);
                  void refundPayment(tenantId, paymentId, {
                    amount: refundAmount,
                    reason: refundReason,
                    allocations: [],
                  })
                    .then(() => reload(tenantId, paymentId))
                    .then(() => {
                      setRefundAmount("");
                      setRefundReason("");
                    })
                    .catch((submitError) =>
                      setError(submitError instanceof Error ? submitError.message : "Refund failed"),
                    )
                    .finally(() => setSubmitting(false));
                }}
              >
                <label className="text-sm">
                  <span className="mb-1 block text-slate-700">Amount</span>
                  <input
                    type="text"
                    inputMode="decimal"
                    className="w-full rounded border border-slate-300 px-2 py-1.5"
                    value={refundAmount}
                    onChange={(event) => setRefundAmount(event.target.value)}
                    placeholder={payment.unappliedAmount}
                    required
                  />
                </label>
                <label className="text-sm">
                  <span className="mb-1 block text-slate-700">Reason</span>
                  <input
                    type="text"
                    className="w-full rounded border border-slate-300 px-2 py-1.5"
                    value={refundReason}
                    onChange={(event) => setRefundReason(event.target.value)}
                    required
                    maxLength={500}
                  />
                </label>
                <button
                  type="submit"
                  disabled={submitting}
                  className="rounded bg-rose-800 px-3 py-2 text-sm font-medium text-white hover:bg-rose-900 disabled:opacity-50"
                >
                  {submitting ? "Processing…" : "Process refund"}
                </button>
              </form>
            </section>
          ) : null}
          {canAllocate && unapplied > 0 ? (
            <section className="space-y-3 rounded-md border border-slate-200 p-4">
              <h2 className="text-lg font-medium text-slate-900">Apply unapplied balance</h2>
              <p className="text-sm text-slate-600">
                Up to {payment.unappliedAmount} {payment.currencyCode} can be allocated to issued invoices for this
                customer.
              </p>
              <form
                className="flex flex-col gap-3 sm:max-w-md"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (!tenantId) {
                    return;
                  }
                  setSubmitting(true);
                  setError(null);
                  void allocatePayment(tenantId, paymentId, {
                    invoiceId,
                    allocatedAmount: allocateAmount,
                  })
                    .then(() => reload(tenantId, paymentId))
                    .then(() => {
                      setInvoiceId("");
                      setAllocateAmount("");
                    })
                    .catch((submitError) =>
                      setError(submitError instanceof Error ? submitError.message : "Allocation failed"),
                    )
                    .finally(() => setSubmitting(false));
                }}
              >
                <label className="text-sm">
                  <span className="mb-1 block text-slate-700">Invoice</span>
                  <select
                    className="w-full rounded border border-slate-300 px-2 py-1.5 font-mono text-xs"
                    value={invoiceId}
                    onChange={(event) => setInvoiceId(event.target.value)}
                    required
                  >
                    <option value="">Select invoice…</option>
                    {openInvoices.map((inv) => (
                      <option key={inv.id} value={inv.id}>
                        {inv.invoiceNumber} · balance {inv.balanceDue} {inv.currencyCode}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="text-sm">
                  <span className="mb-1 block text-slate-700">Amount</span>
                  <input
                    type="text"
                    inputMode="decimal"
                    className="w-full rounded border border-slate-300 px-2 py-1.5"
                    value={allocateAmount}
                    onChange={(event) => setAllocateAmount(event.target.value)}
                    placeholder={payment.unappliedAmount}
                    required
                  />
                </label>
                <button
                  type="submit"
                  disabled={submitting}
                  className="rounded bg-sky-800 px-3 py-2 text-sm font-medium text-white hover:bg-sky-900 disabled:opacity-50"
                >
                  {submitting ? "Allocating…" : "Allocate to invoice"}
                </button>
              </form>
            </section>
          ) : null}
        </>
      ) : null}
    </div>
  );
}