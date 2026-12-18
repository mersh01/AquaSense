"use client";

import { DataTable, DateRangePicker, type DateRange } from "@/components/shared";
import { exportAuditLogsCsv, listAuditLogs, type AuditLogEntry } from "@/lib/api/audit";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { Download } from "lucide-react";
import { useState } from "react";

export default function AuditAdminPage() {
  const tenantId = useActiveTenantId();
  const { can } = useTenantPermissions(tenantId);

  const [actionFilter, setActionFilter] = useState("");
  const [resourceFilter, setResourceFilter] = useState("");
  const [dateRange, setDateRange] = useState<DateRange>({ from: "", to: "" });
  const [exportError, setExportError] = useState<string | null>(null);

  const canRead = !tenantId || can(Permission.auditLogRead);

  const auditQuery = useQuery({
    queryKey: ["audit-logs", tenantId, actionFilter, resourceFilter, dateRange.from, dateRange.to],
    queryFn: () =>
      listAuditLogs(
        tenantId!,
        {
          action: actionFilter.trim() || undefined,
          resourceType: resourceFilter.trim() || undefined,
          from: dateRange.from ? `${dateRange.from}T00:00:00Z` : undefined,
          to: dateRange.to ? `${dateRange.to}T23:59:59Z` : undefined,
        },
        0,
        100,
      ),
    enabled: Boolean(tenantId) && canRead,
  });

  const logs = auditQuery.data?.content ?? [];

  async function handleExport() {
    if (!tenantId) return;
    setExportError(null);
    try {
      const csv = await exportAuditLogsCsv(tenantId, {
        action: actionFilter.trim() || undefined,
        resourceType: resourceFilter.trim() || undefined,
        from: dateRange.from ? `${dateRange.from}T00:00:00Z` : undefined,
        to: dateRange.to ? `${dateRange.to}T23:59:59Z` : undefined,
      });
      const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
      const url = URL.createObjectURL(blob);
      const a = document.createElement("a");
      a.href = url;
      a.download = "audit-logs.csv";
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setExportError(err instanceof Error ? err.message : "Export failed");
    }
  }

  const columns: ColumnDef<AuditLogEntry, unknown>[] = [
    {
      accessorKey: "createdAt",
      header: "Occurred",
      cell: ({ row }) => (
        <span className="whitespace-nowrap text-xs text-slate-600">
          {formatDateTime(row.original.createdAt)}
        </span>
      ),
    },
    {
      accessorKey: "action",
      header: "Action",
      cell: ({ row }) => <span className="font-mono text-xs font-medium">{row.original.action}</span>,
    },
    {
      accessorKey: "resourceType",
      header: "Resource",
      cell: ({ row }) => (
        <div>
          <p className="font-mono text-xs">{row.original.resourceType}</p>
          {row.original.resourceId ? (
            <p className="font-mono text-[11px] text-slate-400">{row.original.resourceId}</p>
          ) : null}
        </div>
      ),
    },
    {
      accessorKey: "actorUserId",
      header: "Actor",
      cell: ({ row }) => (
        <span className="font-mono text-xs text-slate-600">
          {row.original.actorUserId ?? "system"}
        </span>
      ),
    },
  ];

  if (!canRead) {
    return <p className="text-sm text-slate-600">You do not have permission to view audit logs.</p>;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold tracking-tight text-slate-900">Audit Logs</h1>
          <p className="text-sm text-slate-600">
            Immutable, secret-redacted audit trail for tenant and platform operations.
          </p>
        </div>
        {tenantId ? (
          <button
            type="button"
            onClick={() => void handleExport()}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <Download className="h-4 w-4" />
            Export CSV
          </button>
        ) : null}
      </div>

      {!tenantId ? (
        <p className="rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
          Select a tenant in the header to view audit logs.
        </p>
      ) : null}

      {exportError ? <p className="text-sm text-rose-700">{exportError}</p> : null}

      {tenantId ? (
        <DataTable
          data={logs}
          columns={columns}
          loading={auditQuery.isLoading}
          searchPlaceholder="Filter loaded audit entries..."
          toolbarExtra={
            <div className="flex flex-wrap items-center gap-2">
              <input
                type="text"
                value={actionFilter}
                onChange={(e) => setActionFilter(e.target.value)}
                placeholder="Action (e.g. SETTINGS_UPDATED)"
                className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
              />
              <input
                type="text"
                value={resourceFilter}
                onChange={(e) => setResourceFilter(e.target.value)}
                placeholder="Resource type"
                className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
              />
              <DateRangePicker value={dateRange} onChange={setDateRange} presets={false} />
            </div>
          }
        />
      ) : null}
    </div>
  );
}
