"use client";

import {
  downloadLedgerExport,
  getCollectionSummary,
  getLedgerReconciliation,
  getOrganizationAgingBreakdown,
  getReceivablesAging,
  type OrganizationAgingBreakdown,
  importPaymentStatement,
  listLedgerEntries,
  listPayments,
  matchPaymentStatementBatch,
  type CollectionSummary,
  type LedgerEntry,
  type LedgerReconciliation,
  type PaymentSummary,
  type ReceivablesAging,
  type StatementBatch,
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
  const [canReconcile, setCanReconcile] = useState(false);
  const [statementBatch, setStatementBatch] = useState<StatementBatch | null>(null);
  const [organizationUnitId, setOrganizationUnitId] = useState("");
  const [parentOrgUnitId, setParentOrgUnitId] = useState("");
  const [orgBreakdown, setOrgBreakdown] = useState<OrganizationAgingBreakdown | null>(null);
  const [statementJson, setStatementJson] = useState(
    '[{"providerReference":"RCPT-EXAMPLE","amount":"10.00","transactionAt":"2026-08-15T12:00:00Z"}]',
  );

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
          setCanReconcile(hasPermission(permissions.permissionCodes, Permission.paymentReconcile));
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
      {tenantId ? (
        <p className="flex flex-wrap items-end gap-2 text-sm">
          <label>
            <span className="mb-1 block text-slate-600">Organization unit (optional)</span>
            <input
              type="text"
              className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
              value={organizationUnitId}
              onChange={(event) => setOrganizationUnitId(event.target.value)}
              placeholder="UUID for org-scoped aging"
            />
          </label>
          <button
            type="button"
            className="rounded bg-sky-800 px-3 py-1.5 text-xs font-medium text-white hover:bg-sky-900"
            onClick={() => {
              void getReceivablesAging(tenantId, {
                organizationUnitId: organizationUnitId.trim() || undefined,
              })
                .then(setAging)
                .catch((err) => setError(err instanceof Error ? err.message : "Aging load failed"));
            }}
          >
            Apply org scope
          </button>
        </p>
      ) : null}
      {aging ? (
        <section className="rounded border border-slate-200 bg-slate-50 p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Receivables aging</h2>
          {aging.organizationUnitId ? (
            <p className="text-xs text-slate-500">Scoped to org unit {aging.organizationUnitId}</p>
          ) : null}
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
      {tenantId ? (
        <section className="space-y-2 rounded border border-slate-200 bg-white p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Organization aging breakdown</h2>
          <p className="text-slate-600">
            Summarize receivables by immediate child organization units under a parent org unit.
          </p>
          <div className="flex flex-wrap items-end gap-2">
            <label>
              <span className="mb-1 block text-slate-600">Parent organization unit</span>
              <input
                type="text"
                className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
                value={parentOrgUnitId}
                onChange={(event) => setParentOrgUnitId(event.target.value)}
                placeholder="Parent org UUID"
              />
            </label>
            <button
              type="button"
              className="rounded bg-slate-800 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-900"
              onClick={() => {
                const parent = parentOrgUnitId.trim();
                if (!parent) {
                  setError("Enter a parent organization unit ID");
                  return;
                }
                void getOrganizationAgingBreakdown(tenantId, parent)
                  .then(setOrgBreakdown)
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Breakdown load failed"),
                  );
              }}
            >
              Load breakdown
            </button>
          </div>
          {orgBreakdown?.rows.length ? (
            <div className="mt-3 overflow-x-auto">
              <table className="min-w-full text-left text-xs">
                <thead className="text-slate-500">
                  <tr>
                    <th className="py-1 pr-3">Organization unit</th>
                    <th className="py-1 pr-3">Outstanding</th>
                    <th className="py-1 pr-3">Open invoices</th>
                  </tr>
                </thead>
                <tbody>
                  {orgBreakdown.rows.map((row) => (
                    <tr key={row.organizationUnitId} className="border-t border-slate-100">
                      <td className="py-1 pr-3 font-mono">{row.organizationUnitId}</td>
                      <td className="py-1 pr-3">{row.aging.totalOutstanding}</td>
                      <td className="py-1 pr-3">{row.aging.openInvoiceCount}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ) : orgBreakdown ? (
            <p className="text-slate-500">No child organization rows for this parent.</p>
          ) : null}
        </section>
      ) : null}
      {canReconcile && tenantId ? (
        <section className="space-y-3 rounded border border-indigo-200 p-4 text-sm">
          <h2 className="text-base font-medium text-slate-800">Provider statement reconciliation</h2>
          <p className="text-slate-600">
            Import a provider statement batch (JSON array of lines), then run matching to record discrepancies.
          </p>
          <textarea
            className="w-full rounded border border-slate-300 p-2 font-mono text-xs"
            rows={4}
            value={statementJson}
            onChange={(event) => setStatementJson(event.target.value)}
          />
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              className="rounded bg-indigo-800 px-3 py-1.5 text-xs font-medium text-white hover:bg-indigo-900"
              onClick={() => {
                try {
                  const lines = JSON.parse(statementJson) as {
                    providerReference: string;
                    amount: string;
                    transactionAt: string;
                  }[];
                  const ref = `STMT-${new Date().toISOString().slice(0, 10)}`;
                  void importPaymentStatement(tenantId, {
                    provider: "MANUAL",
                    statementReference: ref,
                    periodFrom: "2026-08-01",
                    periodTo: "2026-08-31",
                    lines,
                  })
                    .then((batch) => setStatementBatch(batch))
                    .catch((err) =>
                      setError(err instanceof Error ? err.message : "Import failed"),
                    );
                } catch {
                  setError("Statement lines must be valid JSON");
                }
              }}
            >
              Import statement
            </button>
            {statementBatch ? (
              <button
                type="button"
                className="rounded bg-slate-700 px-3 py-1.5 text-xs font-medium text-white hover:bg-slate-800"
                onClick={() => {
                  void matchPaymentStatementBatch(tenantId, statementBatch.id)
                    .then((batch) => setStatementBatch(batch))
                    .catch((err) =>
                      setError(err instanceof Error ? err.message : "Match failed"),
                    );
                }}
              >
                Run matching
              </button>
            ) : null}
          </div>
          {statementBatch ? (
            <p className="text-slate-700">
              Batch {statementBatch.statementReference} · {statementBatch.status} · matched{" "}
              {statementBatch.matchedCount} · discrepancies {statementBatch.discrepancyCount} · unmatched internal{" "}
              {statementBatch.unmatchedInternalCount}
            </p>
          ) : null}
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