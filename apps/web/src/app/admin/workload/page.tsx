"use client";

import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import {
  fetchTenantWorkload,
  type TenantWorkloadResourceHealth,
  type TenantWorkloadSnapshot,
} from "@/lib/api/tenant-workload";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

function formatLimit(limit: number | null): string {
  return limit === null ? "No limit" : String(limit);
}

export default function TenantWorkloadPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [snapshot, setSnapshot] = useState<TenantWorkloadSnapshot | null>(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const canRead =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.tenantSettingsRead);
      setVisible(canRead);
      if (!canRead) {
        return;
      }
      setSnapshot(await fetchTenantWorkload(activeTenantId));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load workload");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    function refresh() {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id);
      } else {
        setSnapshot(null);
      }
    }
    refresh();
    window.addEventListener("aquasense-tenant-changed", refresh);
    return () => window.removeEventListener("aquasense-tenant-changed", refresh);
  }, [load]);

  return (
    <div className="mx-auto max-w-3xl space-y-4 p-6">
      <div>
        <p className="text-sm text-slate-500">
          <Link href="/" className="text-sky-700 hover:underline">
            Home
          </Link>
        </p>
        <h1 className="mt-2 text-2xl font-semibold text-slate-900">Tenant workload</h1>
        <p className="text-sm text-slate-600">
          Usage versus configured caps for the selected utility. Quota changes are made by platform
          operators only.
        </p>
      </div>

      {!tenantId && (
        <p className="rounded-md border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
          Select a tenant from the header to view workload.
        </p>
      )}

      {tenantId && !visible && !loading && (
        <p className="rounded-md border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
          You need <code className="text-xs">tenant.settings.read</code> to view this page.
        </p>
      )}

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {loading && <p className="text-sm text-slate-500">Loading…</p>}

      {snapshot && visible && (
        <section className="overflow-hidden rounded-lg border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
              <tr>
                <th className="px-4 py-3 font-medium">Resource</th>
                <th className="px-4 py-3 font-medium">Used</th>
                <th className="px-4 py-3 font-medium">Limit</th>
                <th className="px-4 py-3 font-medium">Status</th>
              </tr>
            </thead>
            <tbody>
              <WorkloadRow
                label="Customers"
                used={snapshot.usage.customers}
                limit={snapshot.limits.maxCustomers}
                health={healthFor(snapshot, "customers")}
              />
              <WorkloadRow
                label="Service connections"
                used={snapshot.usage.serviceConnections}
                limit={snapshot.limits.maxServiceConnections}
                health={healthFor(snapshot, "serviceConnections")}
              />
              <WorkloadRow
                label="Devices"
                used={snapshot.usage.devices}
                limit={snapshot.limits.maxDevices}
                health={healthFor(snapshot, "devices")}
              />
              <WorkloadRow
                label="Active memberships"
                used={snapshot.usage.tenantMemberships}
                limit={snapshot.limits.maxTenantMemberships}
                health={healthFor(snapshot, "tenantMemberships")}
              />
            </tbody>
          </table>
        </section>
      )}
    </div>
  );
}

function healthFor(
  snapshot: TenantWorkloadSnapshot,
  resource: string,
): TenantWorkloadResourceHealth | undefined {
  return snapshot.resources?.find((row) => row.resource === resource);
}

function WorkloadRow({
  label,
  used,
  limit,
  health,
}: {
  label: string;
  used: number;
  limit: number | null;
  health?: TenantWorkloadResourceHealth;
}) {
  const status = health?.status ?? (limit !== null && used >= limit ? "AT_LIMIT" : "OK");
  const usedClass =
    status === "AT_LIMIT"
      ? "font-medium text-rose-800"
      : status === "NEAR_LIMIT"
        ? "font-medium text-amber-800"
        : "text-slate-700";
  return (
    <tr className="border-b border-slate-100 last:border-0">
      <td className="px-4 py-3 font-medium text-slate-900">{label}</td>
      <td className={`px-4 py-3 ${usedClass}`}>{used}</td>
      <td className="px-4 py-3 text-slate-700">{formatLimit(limit)}</td>
      <td className="px-4 py-3">
        <WorkloadStatusBadge status={status} percent={health?.utilizationPercent ?? null} />
      </td>
    </tr>
  );
}

function WorkloadStatusBadge({
  status,
  percent,
}: {
  status: string;
  percent: number | null;
}) {
  if (status === "OK" && percent === null) {
    return <span className="text-slate-500">—</span>;
  }
  const label =
    status === "AT_LIMIT"
      ? "At limit"
      : status === "NEAR_LIMIT"
        ? "Near limit"
        : percent !== null
          ? `${Math.round(percent)}% used`
          : "OK";
  const tone =
    status === "AT_LIMIT"
      ? "bg-rose-50 text-rose-800 ring-rose-200"
      : status === "NEAR_LIMIT"
        ? "bg-amber-50 text-amber-900 ring-amber-200"
        : "bg-slate-50 text-slate-700 ring-slate-200";
  return (
    <span className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ring-1 ${tone}`}>
      {label}
    </span>
  );
}