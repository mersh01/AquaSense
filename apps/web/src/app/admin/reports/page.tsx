"use client";

import { listOrganizationUnits, type OrganizationUnit } from "@/lib/api/organization";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getOperationalIndicators, type OperationalIndicators } from "@/lib/api/reports";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function ReportsAdminPage() {
  const tenantId = useActiveTenantId();
  const [visible, setVisible] = useState(true);
  const [units, setUnits] = useState<OrganizationUnit[]>([]);
  const [selectedUnitId, setSelectedUnitId] = useState("");
  const [indicators, setIndicators] = useState<OperationalIndicators | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(
    async (activeTenantId: string, unitId?: string) => {
      setLoading(true);
      setError(null);
      try {
        const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
        const canRead =
          permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.reportDashboardRead);
        setVisible(canRead);
        if (!canRead) return;

        const [orgUnits, metrics] = await Promise.all([
          listOrganizationUnits(activeTenantId).catch(() => [] as OrganizationUnit[]),
          getOperationalIndicators(activeTenantId, unitId || undefined),
        ]);
        setUnits(orgUnits);
        setIndicators(metrics);
      } catch (e) {
        setError(e instanceof Error ? e.message : "Failed to load indicators");
      } finally {
        setLoading(false);
      }
    },
    [],
  );

  useEffect(() => {
    if (tenantId) {
      void load(tenantId, selectedUnitId);
    }
  }, [tenantId, load, selectedUnitId]);

  if (!visible) {
    return <p className="text-sm text-slate-600">You do not have permission to view reports.</p>;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Operational &amp; Billing Indicators</h1>
          <p className="text-sm text-slate-600">
            Scoped KPIs reconciled directly from authorized customer, meter, consumption, and billing records.
          </p>
        </div>
        {units.length > 0 && tenantId && (
          <select
            value={selectedUnitId}
            onChange={(e) => setSelectedUnitId(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
          >
            <option value="">All Organization Units (Tenant-wide)</option>
            {units.map((u) => (
              <option key={u.id} value={u.id}>
                {u.name} ({u.code})
              </option>
            ))}
          </select>
        )}
      </div>

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {loading && <p className="text-sm text-slate-500">Loading indicators...</p>}

      {indicators && (
        <>
        <p className="text-xs text-slate-500">
          Fresh as of {new Date(indicators.computedAt).toLocaleString()}
          {indicators.coverageDescription ? ` · ${indicators.coverageDescription}` : ""}
          {indicators.currencyCode ? ` · Currency: ${indicators.currencyCode}` : ""}
        </p>
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <MetricCard label="Customers" value={String(indicators.totalCustomers)} />
          <MetricCard
            label="Connections (Active / Total)"
            value={`${indicators.activeConnections} / ${indicators.totalConnections}`}
          />
          <MetricCard
            label="Meters (Installed / Total)"
            value={`${indicators.installedMeters} / ${indicators.totalMeters}`}
          />
          <MetricCard label="Open Alerts" value={String(indicators.openAlertCount)} />
          <MetricCard
            label="Billed Consumption"
            value={`${indicators.billedConsumption} ${indicators.consumptionUnit ?? "m3"}`}
          />
          <MetricCard label="Issued Invoices" value={String(indicators.issuedInvoiceCount)} />
          <MetricCard
            label="Total Billed"
            value={
              indicators.currencyCode
                ? `${indicators.totalBilledAmount} ${indicators.currencyCode}`
                : indicators.totalBilledAmount
            }
          />
          <MetricCard
            label="Paid / Outstanding"
            value={`${indicators.totalPaidAmount} / ${indicators.outstandingBilledAmount}`}
          />
        </div>
        {indicators.metricDefinitions && indicators.metricDefinitions.length > 0 && (
          <details className="rounded-lg border border-slate-200 bg-white p-4 text-sm">
            <summary className="cursor-pointer font-medium text-slate-800">Metric definitions</summary>
            <ul className="mt-3 space-y-2 text-slate-600">
              {indicators.metricDefinitions.map((m) => (
                <li key={m.code}>
                  <span className="font-medium text-slate-800">{m.label}</span> ({m.unit}) — {m.description}
                </li>
              ))}
            </ul>
          </details>
        )}
        </>
      )}
    </div>
  );
}

function MetricCard({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <div className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</div>
      <div className="mt-2 text-2xl font-semibold text-slate-900">{value}</div>
    </div>
  );
}
