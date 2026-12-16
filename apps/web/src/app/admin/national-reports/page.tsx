"use client";

import {
  getNationalIndicatorsForTenant,
  type NationalIndicatorsReport,
} from "@/lib/api/reports";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function NationalReportsPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [canRead, setCanRead] = useState(false);
  const [report, setReport] = useState<NationalIndicatorsReport | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const allowed =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.reportNationalRead);
      setCanRead(allowed);
      if (!allowed) {
        setReport(null);
        return;
      }
      const data = await getNationalIndicatorsForTenant(activeTenantId);
      setReport(data);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load");
      setReport(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id);
      } else {
        setLoading(false);
        setCanRead(false);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">National aggregate indicators</h1>
        <p className="text-sm text-slate-600">
          Authorized users with <code className="text-xs">report.national.read</code> see aggregates
          across tenants that participate in national reporting. Assign the National report viewer
          role or grant the permission via a custom role.
        </p>
      </div>
      {!tenantId ? (
        <p className="text-sm text-amber-700">Select a tenant in the header.</p>
      ) : null}
      {loading && <p className="text-sm text-slate-500">Loading…</p>}
      {!loading && tenantId && !canRead ? (
        <div className="rounded-md border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
          You do not have <code className="text-xs">report.national.read</code> for this tenant.
          Platform operators can open{" "}
          <a href="/platform/tenants" className="font-medium text-sky-800 hover:underline">
            Platform tenants
          </a>{" "}
          for national participation controls and platform-wide aggregates.
        </div>
      ) : null}
      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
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
                    <td className="py-2 pr-3">{row.tenantName}</td>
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
      <p className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</p>
      <p className="mt-1 text-2xl font-semibold text-slate-900">{value}</p>
    </div>
  );
}