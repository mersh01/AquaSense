"use client";

import {
  downloadLedgerExport,
  getCollectionSummary,
  getLedgerReconciliation,
  getReceivablesAging,
  listLedgerEntries,
  listPayments,
  type CollectionSummary,
  type LedgerEntry,
  type LedgerReconciliation,
  type PaymentSummary,
  type ReceivablesAging,
} from "@/lib/api/payments";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useEffect, useState } from "react";

export default function PaymentsPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [payments, setPayments] = useState<PaymentSummary[]>([]);
  const [aging, setAging] = useState<ReceivablesAging | null>(null);
  const [collections, setCollections] = useState<CollectionSummary | null>(null);
  const [ledgerEntries, setLedgerEntries] = useState<LedgerEntry[]>([]);
  const [reconciliation, setReconciliation] = useState<LedgerReconciliation | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id) {
      return;
    }
    void Promise.all([
      listPayments(id),
      getReceivablesAging(id).catch(() => null),
      getCollectionSummary(id).catch(() => null),
      listLedgerEntries(id, { size: 8 }).catch(() => ({ content: [] })),
      getLedgerReconciliation(id).catch(() => null),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(([page, agingReport, collectionReport, ledgerPage, ledgerRecon, permissions]) => {
        setPayments(page.content);
        setAging(agingReport);
        setCollections(collectionReport);
        setLedgerEntries(ledgerPage.content);
        setReconciliation(ledgerRecon);
        if (permissions !== null) {
          setVisible(hasPermission(permissions.permissionCodes, Permission.paymentRead));
        }
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load payments"),
      );
  }, []);

  if (!visible) {
    return <p className="text-sm text-slate-600">You do not have permission to view payments.</p>;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Payments</h1>
        <p className="text-sm text-slate-600">
          Verified manual payments for the selected tenant. Record new payments from an invoice
          detail page.
        </p>
      </div>
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {collections ? (
        <section className="rounded border border-slate-200 bg-white p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Collections</h2>
          <p className="mt-1 text-slate-600">
            {collections.fromDate} – {collections.toDate}: {collections.totalCollected}{" "}
            {collections.currencyCode} collected across {collections.paymentCount} verified payment
            {collections.paymentCount === 1 ? "" : "s"} (default last 30 days when dates omitted).
          </p>
        </section>
      ) : null}
      {reconciliation ? (
        <section className="rounded border border-slate-200 bg-white p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Ledger reconciliation</h2>
          <p className="mt-1 text-slate-600">
            As of {reconciliation.asOfDate}: ledger net {reconciliation.ledgerNetReceivable}{" "}
            {reconciliation.currencyCode} vs aging outstanding {reconciliation.agingOutstanding} (difference{" "}
            {reconciliation.difference}).
          </p>
        </section>
      ) : null}
      {tenantId && reconciliation ? (
        <p className="text-sm">
          <button
            type="button"
            className="text-sky-800 hover:underline"
            onClick={() => {
              void downloadLedgerExport(tenantId).catch((err) =>
                setError(err instanceof Error ? err.message : "Export failed"),
              );
            }}
          >
            Download ledger CSV (up to 5,000 rows)
          </button>
        </p>
      ) : null}
      {ledgerEntries.length ? (
        <section className="rounded border border-slate-200 bg-slate-50 p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Recent ledger entries</h2>
          <ul className="mt-2 space-y-1">
            {ledgerEntries.map((row) => (
              <li key={row.id} className="font-mono text-xs text-slate-700">
                {row.effectiveAt} · {row.entryType} · {row.signedAmount} {row.currencyCode} · {row.referenceCode}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      {aging ? (
        <section className="rounded border border-slate-200 bg-slate-50 p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Receivables aging</h2>
          <p className="mt-1 text-slate-600">
            As of {aging.asOfDate}: {aging.openInvoiceCount} open invoice
            {aging.openInvoiceCount === 1 ? "" : "s"} · {aging.totalOutstanding} {aging.currencyCode}{" "}
            outstanding
          </p>
          <dl className="mt-3 grid gap-2 sm:grid-cols-3 lg:grid-cols-5">
            <div>
              <dt className="text-slate-500">Current</dt>
              <dd className="font-medium text-slate-900">{aging.buckets.current}</dd>
            </div>
            <div>
              <dt className="text-slate-500">1–30 days</dt>
              <dd className="font-medium text-slate-900">{aging.buckets.days1To30}</dd>
            </div>
            <div>
              <dt className="text-slate-500">31–60 days</dt>
              <dd className="font-medium text-slate-900">{aging.buckets.days31To60}</dd>
            </div>
            <div>
              <dt className="text-slate-500">61–90 days</dt>
              <dd className="font-medium text-slate-900">{aging.buckets.days61To90}</dd>
            </div>
            <div>
              <dt className="text-slate-500">Over 90 days</dt>
              <dd className="font-medium text-slate-900">{aging.buckets.daysOver90}</dd>
            </div>
          </dl>
        </section>
      ) : null}
      <table className="w-full border-collapse text-sm">
        <thead>
          <tr className="border-b border-slate-200 text-left text-slate-600">
            <th className="py-2 pr-2">Reference</th>
            <th className="py-2 pr-2">Amount</th>
            <th className="py-2 pr-2">Unapplied</th>
            <th className="py-2 pr-2">Status</th>
            <th className="py-2 pr-2">Customer</th>
            <th className="py-2 pr-2">Received</th>
          </tr>
        </thead>
        <tbody>
          {payments.map((row) => (
            <tr key={row.id} className="border-b border-slate-100">
              <td className="py-2 pr-2">
                <Link
                  href={`/admin/payments/${row.id}`}
                  className="font-mono text-xs text-sky-800 hover:underline"
                >
                  {row.providerReference}
                </Link>
              </td>
              <td className="py-2 pr-2">
                {row.amount} {row.currencyCode}
              </td>
              <td className="py-2 pr-2">
                {row.unappliedAmount} {row.currencyCode}
              </td>
              <td className="py-2 pr-2">{row.status}</td>
              <td className="py-2 pr-2">
                <Link href={`/admin/customers`} className="font-mono text-xs text-sky-800 hover:underline">
                  {row.customerId}
                </Link>
              </td>
              <td className="py-2 pr-2 text-xs text-slate-500">{row.receivedAt}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {tenantId && payments.length === 0 && !error ? (
        <p className="text-sm text-slate-500">No payments recorded yet.</p>
      ) : null}
      <Link href="/admin/billing" className="text-sm text-sky-700 hover:underline">
        ← Billing
      </Link>
    </div>
  );
}