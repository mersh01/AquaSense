"use client";

import { exportAuditLogsCsv, listAuditLogs, type AuditLogEntry } from "@/lib/api/audit";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function AuditAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [logs, setLogs] = useState<AuditLogEntry[]>([]);
  const [actionFilter, setActionFilter] = useState("");
  const [resourceFilter, setResourceFilter] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(
    async (activeTenantId: string) => {
      setLoading(true);
      setError(null);
      try {
        const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
        const canRead =
          permissions === null || hasPermission(permissions.permissionCodes, Permission.auditLogRead);
        setVisible(canRead);
        if (!canRead) return;
        const page = await listAuditLogs(activeTenantId, {
          action: actionFilter.trim() || undefined,
          resourceType: resourceFilter.trim() || undefined,
        });
        setLogs(page.content);
      } catch (e) {
        setError(e instanceof Error ? e.message : "Failed to load audit logs");
      } finally {
        setLoading(false);
      }
    },
    [actionFilter, resourceFilter],
  );

  useEffect(() => {
    const sync = () => {
      const current = getDevTenantId();
      setTenantId(current);
      if (current) {
        void load(current);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  async function handleExport() {
    if (!tenantId) return;
    try {
      const csv = await exportAuditLogsCsv(tenantId, {
        action: actionFilter.trim() || undefined,
        resourceType: resourceFilter.trim() || undefined,
      });
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "audit-logs.csv";
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Export failed");
    }
  }

  if (!visible) {
    return <p className="text-sm text-slate-600">You do not have permission to view audit logs.</p>;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Audit Logs</h1>
          <p className="text-sm text-slate-600">
            Immutable, secret-redacted audit trail for tenant and platform operations.
          </p>
        </div>
        {tenantId && (
          <button
            type="button"
            onClick={() => void handleExport()}
            className="rounded-md border border-slate-300 bg-white px-3 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            Export CSV
          </button>
        )}
      </div>

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      <div className="flex flex-wrap gap-3 rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <input
          type="text"
          value={actionFilter}
          onChange={(e) => setActionFilter(e.target.value)}
          placeholder="Filter by action (e.g. TENANT_SUSPENDED)"
          className="flex-1 min-w-[14rem] rounded-md border border-slate-300 px-3 py-1.5 text-sm"
        />
        <input
          type="text"
          value={resourceFilter}
          onChange={(e) => setResourceFilter(e.target.value)}
          placeholder="Filter by resource type (e.g. TENANT)"
          className="flex-1 min-w-[14rem] rounded-md border border-slate-300 px-3 py-1.5 text-sm"
        />
      </div>

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        {loading ? (
          <p className="text-sm text-slate-500">Loading audit logs...</p>
        ) : logs.length === 0 ? (
          <p className="text-sm text-slate-500">No audit records match the current filter.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead>
                <tr className="text-left text-slate-500">
                  <th className="py-2 pr-4">Timestamp</th>
                  <th className="py-2 pr-4">Action</th>
                  <th className="py-2 pr-4">Resource</th>
                  <th className="py-2">New Values</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {logs.map((row) => (
                  <tr key={row.id}>
                    <td className="py-2 pr-4 whitespace-nowrap text-xs text-slate-500">
                      {new Date(row.createdAt).toLocaleString()}
                    </td>
                    <td className="py-2 pr-4 font-medium text-slate-900">{row.action}</td>
                    <td className="py-2 pr-4">
                      {row.resourceType}
                      {row.resourceId ? ` (${row.resourceId.slice(0, 8)}…)` : ""}
                    </td>
                    <td className="py-2 font-mono text-xs text-slate-600">
                      {JSON.stringify(row.newValues)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
