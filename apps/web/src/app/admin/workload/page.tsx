"use client";

import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { fetchTenantWorkload, type TenantWorkloadSnapshot } from "@/lib/api/tenant-workload";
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
              </tr>
            </thead>
            <tbody>
              <WorkloadRow
                label="Customers"
                used={snapshot.usage.customers}
                limit={snapshot.limits.maxCustomers}
              />
              <WorkloadRow
                label="Service connections"
                used={snapshot.usage.serviceConnections}
                limit={snapshot.limits.maxServiceConnections}
              />
              <WorkloadRow
                label="Devices"
                used={snapshot.usage.devices}
                limit={snapshot.limits.maxDevices}
              />
              <WorkloadRow
                label="Active memberships"
                used={snapshot.usage.tenantMemberships}
                limit={snapshot.limits.maxTenantMemberships}
              />
            </tbody>
          </table>
        </section>
      )}
    </div>
  );
}

function WorkloadRow({
  label,
  used,
  limit,
}: {
  label: string;
  used: number;
  limit: number | null;
}) {
  const atCap = limit !== null && used >= limit;
  return (
    <tr className="border-b border-slate-100 last:border-0">
      <td className="px-4 py-3 font-medium text-slate-900">{label}</td>
      <td className={`px-4 py-3 ${atCap ? "font-medium text-amber-800" : "text-slate-700"}`}>
        {used}
      </td>
      <td className="px-4 py-3 text-slate-700">{formatLimit(limit)}</td>
    </tr>
  );
}