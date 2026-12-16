"use client";

import { getNationalIndicators, type NationalIndicatorsReport } from "@/lib/api/reports";
import { useEffect, useState } from "react";

export default function NationalReportsPage() {
  const [report, setReport] = useState<NationalIndicatorsReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    void getNationalIndicators()
      .then(setReport)
      .catch((e) => setError(e instanceof Error ? e.message : "Failed to load"))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">National aggregate indicators</h1>
        <p className="text-sm text-slate-600">
          Platform-operator view across tenants that participate in national reporting. No tenant
          header is used; tenant business APIs remain blocked for platform operators.
        </p>
      </div>
      {loading && <p className="text-sm text-slate-500">Loading…</p>}
      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error} — sign in as a platform operator (ROLE_PLATFORM_OPERATOR) in dev or OIDC.
        </div>
      )}
      {report && (
        <>
          <p className="text-xs text-slate-500">
            Fresh as of {new Date(report.computedAt).toLocaleString()}
            {report.coverageDescription ? ` · ${report.coverageDescription}` : ""}
            {report.currencyNote ? ` · ${report.currencyNote}` : ""}
          </p>
          <section className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <StatCard label="Participating tenants" value={String(report.participatingTenantCount)} />
            <StatCard label="Total customers" value={String(report.totals.totalCustomers)} />
            <StatCard label="Active connections" value={String(report.totals.activeConnections)} />
            <StatCard label="Open alerts" value={String(report.totals.openAlertCount)} />
            <StatCard
              label="Outstanding billed"
              value={report.totals.outstandingBilledAmount}
            />
          </section>
          <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <h2 className="text-lg font-medium text-slate-900">Per-tenant breakdown</h2>
            <table className="mt-3 min-w-full divide-y divide-slate-200 text-sm">
              <thead>
                <tr className="text-left text-slate-500">
                  <th className="py-2 pr-3">Tenant</th>
                  <th className="py-2 pr-3">Customers</th>
                  <th className="py-2 pr-3">Connections</th>
                  <th className="py-2 pr-3">Meters</th>
                  <th className="py-2">Outstanding</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {report.tenants.map((row) => (
                  <tr key={row.tenantId}>
                    <td className="py-2 pr-3">
                      <span className="font-medium">{row.tenantName}</span>
                      <span className="ml-2 text-xs text-slate-500">{row.tenantCode}</span>
                    </td>
                    <td className="py-2 pr-3">{row.totalCustomers}</td>
                    <td className="py-2 pr-3">{row.activeConnections}</td>
                    <td className="py-2 pr-3">{row.installedMeters}</td>
                    <td className="py-2">{row.outstandingBilledAmount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        </>
      )}
    </div>
  );
}

function StatCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <p className="text-xs uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-900">{value}</p>
    </div>
  );
}