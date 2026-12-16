"use client";

import {
  listMaintenanceRequests,
  listWorkOrders,
  type MaintenanceRequest,
  type WorkOrder,
} from "@/lib/api/maintenance";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function MaintenanceAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [requests, setRequests] = useState<MaintenanceRequest[]>([]);
  const [workOrders, setWorkOrders] = useState<WorkOrder[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const canRead =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.maintenanceRequestRead) ||
        hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderRead);
      setVisible(canRead);
      if (!canRead) {
        return;
      }
      const [requestPage, workOrderPage] = await Promise.all([
        listMaintenanceRequests(activeTenantId),
        listWorkOrders(activeTenantId),
      ]);
      setRequests(requestPage.content);
      setWorkOrders(workOrderPage.content);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Failed to load maintenance data");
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
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  if (!visible) {
    return (
      <p className="text-sm text-slate-600">You do not have permission to view maintenance.</p>
    );
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Maintenance</h1>
        <p className="mt-1 text-sm text-slate-600">
          Service requests and field work orders for the selected tenant.
        </p>
      </div>
      {!tenantId ? (
        <p className="text-sm text-amber-700">Select a tenant to load maintenance records.</p>
      ) : null}
      {error ? <p className="text-sm text-red-600">{error}</p> : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Requests</h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className="px-3 py-2 font-medium">Issue</th>
                <th className="px-3 py-2 font-medium">Priority</th>
                <th className="px-3 py-2 font-medium">Status</th>
                <th className="px-3 py-2 font-medium">Connection</th>
                <th className="px-3 py-2 font-medium">Created</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {requests.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    No maintenance requests.
                  </td>
                </tr>
              ) : (
                requests.map((row) => (
                  <tr key={row.id}>
                    <td className="px-3 py-2">
                      <span className="font-medium text-slate-900">{row.issueType}</span>
                      <p className="max-w-md truncate text-xs text-slate-500">{row.description}</p>
                    </td>
                    <td className="px-3 py-2">{row.priority}</td>
                    <td className="px-3 py-2">{row.status}</td>
                    <td className="px-3 py-2 font-mono text-xs">
                      {row.serviceConnectionId ?? row.deviceId ?? "—"}
                    </td>
                    <td className="px-3 py-2 whitespace-nowrap">
                      {new Date(row.createdAt).toLocaleString()}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Work orders</h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className="px-3 py-2 font-medium">ID</th>
                <th className="px-3 py-2 font-medium">Status</th>
                <th className="px-3 py-2 font-medium">Assigned</th>
                <th className="px-3 py-2 font-medium">Scheduled</th>
                <th className="px-3 py-2 font-medium">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {workOrders.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    No work orders.
                  </td>
                </tr>
              ) : (
                workOrders.map((row) => (
                  <tr key={row.id}>
                    <td className="px-3 py-2 font-mono text-xs">{row.id.slice(0, 8)}…</td>
                    <td className="px-3 py-2">{row.status}</td>
                    <td className="px-3 py-2 font-mono text-xs">{row.assignedTo ?? "—"}</td>
                    <td className="px-3 py-2 whitespace-nowrap">
                      {row.scheduledAt ? new Date(row.scheduledAt).toLocaleString() : "—"}
                    </td>
                    <td className="px-3 py-2">
                      <Link
                        href={`/admin/maintenance/work-orders/${row.id}`}
                        className="text-sky-700 hover:underline"
                      >
                        View
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}