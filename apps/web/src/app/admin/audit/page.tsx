"use client";

import { DataTable, DateRangePicker, DetailDrawer, ErrorAlert, PageHeader, SearchableSelect } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { exportAuditLogsCsv, listAuditFilterOptions, listAuditLogs, type AuditLogEntry } from "@/lib/api/audit";
import { listTenantMembers } from "@/lib/api/roles";
import { listStaffInvitations } from "@/lib/api/staff";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { Download } from "lucide-react";
import { useState } from "react";

export default function AuditAdminPage() {
  return <TenantAccess permission={Permission.auditLogRead}>{(id) => <AuditLogs tenantId={id} />}</TenantAccess>;
}

const initial = { action: "", resourceType: "", from: "", to: "" };

function AuditLogs({ tenantId }: { tenantId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<AuditLogEntry | null>(null);
  const [filters, setFilters] = useState(initial);
  const [exporting, setExporting] = useState(false);
  const [exportError, setExportError] = useState<string | null>(null);
  const invalid = Boolean(filters.from && filters.to && filters.from > filters.to);
  const params = {
    action: filters.action.trim() || undefined,
    resourceType: filters.resourceType.trim() || undefined,
    from: filters.from ? `${filters.from}T00:00:00Z` : undefined,
    to: filters.to ? `${filters.to}T23:59:59.999999Z` : undefined,
  };
  const query = useQuery({
    queryKey: ["audit-logs", tenantId, params, page],
    queryFn: () => listAuditLogs(tenantId, params, page, 20),
    enabled: !invalid,
    retry: false,
  });
  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
    enabled: can(Permission.roleRead),
  });
  const invitations = useQuery({
    queryKey: ["staff-invitations", tenantId],
    queryFn: () => listStaffInvitations(tenantId),
    enabled: can(Permission.staffInvite),
  });
  const filterOptions = useQuery({
    queryKey: ["audit-logs", tenantId, "filter-options"],
    queryFn: () => listAuditFilterOptions(tenantId),
  });
  const actionOptions = (filterOptions.data?.actions ?? []).map((action) => ({
    value: action,
    label: humanizeToken(action),
  }));
  const resourceOptions = (filterOptions.data?.resourceTypes ?? []).map((resourceType) => ({
    value: resourceType,
    label: humanizeToken(resourceType),
  }));
  const memberLabels = new Map((members.data ?? []).map((member) => [
    member.id,
    [member.fullName, member.email].filter(Boolean).join(" · ") || "Staff member",
  ]));
  const invitationLabels = new Map((invitations.data ?? []).map((invitation) => [
    invitation.id,
    `${invitation.inviteeName} · ${invitation.phoneE164}`,
  ]));

  function update(changes: Partial<typeof initial>) {
    setFilters({ ...filters, ...changes });
    setPage(0);
    setExportError(null);
  }

  async function handleExport() {
    if (invalid || exporting) return;
    setExporting(true);
    setExportError(null);
    try {
      const csv = await exportAuditLogsCsv(tenantId, params);
      if (getDevTenantId() !== tenantId) return;
      const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
      const link = document.createElement("a");
      link.href = url;
      link.download = "audit-logs.csv";
      link.click();
      URL.revokeObjectURL(url);
    } catch {
      setExportError("Could not export audit entries.");
    } finally {
      setExporting(false);
    }
  }

  const columns: ColumnDef<AuditLogEntry>[] = [
    { accessorKey: "createdAt", header: "Occurred", cell: ({ row }) => formatDateTime(row.original.createdAt) },
    { accessorKey: "action", header: "Action", cell: ({ row }) => (
      <button className="text-left font-medium text-sky-800 underline underline-offset-4"
        onClick={() => setSelected(row.original)}>{row.original.action}</button>
    ) },
    { accessorKey: "resourceType", header: "Resource", cell: ({ row }) => (
      <div>
        <p className="font-medium text-slate-900">{auditResourceLabel(row.original, invitationLabels)}</p>
        <p className="text-xs text-slate-500">{humanizeToken(row.original.resourceType)}</p>
      </div>
    ) },
    { accessorKey: "actorUserId", header: "Actor", cell: ({ row }) => (
      <div>
        <p className="font-medium text-slate-900">{auditActorLabel(row.original, memberLabels)}</p>
      </div>
    ) },
  ];
  return (
    <div className="space-y-5">
      <PageHeader title="Audit logs" description="Select an action to inspect changes. CSV exports include up to 5,000 matching entries." actions={
        <button className="control" disabled={invalid || exporting} onClick={() => void handleExport()}>
          <Download size={16} />{exporting ? "Exporting…" : "Export CSV"}
        </button>
      } />
      <div className="panel flex flex-wrap items-end gap-3 text-sm">
        <label className="min-w-0 flex-1">Action
          <SearchableSelect
            id="audit-action"
            options={actionOptions}
            value={filters.action || null}
            onChange={(value) => update({ action: value ?? "" })}
            placeholder="All actions"
            searchPlaceholder="Search actions"
            loading={filterOptions.isFetching && actionOptions.length === 0}
            error={filterOptions.isError ? filterOptions.error.message : null}
            emptyMessage="No actions match"
          />
        </label>
        <label className="min-w-0 flex-1">Resource type
          <SearchableSelect
            id="audit-resource-type"
            options={resourceOptions}
            value={filters.resourceType || null}
            onChange={(value) => update({ resourceType: value ?? "" })}
            placeholder="All resource types"
            searchPlaceholder="Search resource types"
            loading={filterOptions.isFetching && resourceOptions.length === 0}
            error={filterOptions.isError ? filterOptions.error.message : null}
            emptyMessage="No resource types match"
          />
        </label>
        <div className="min-w-0 space-y-1">
          <p>Date range (UTC)</p>
          <DateRangePicker value={{ from: filters.from, to: filters.to }} onChange={update} presets={false} />
        </div>
        <button className="control" onClick={() => update(initial)}>Reset</button>
      </div>
      <ErrorAlert message={exportError} />
      {invalid ? <ErrorAlert message="Start date must not be after end date." />
        : query.isError ? <ErrorAlert message="Could not load audit entries." onRetry={() => void query.refetch()} />
        : <DataTable data={query.data?.content ?? []} columns={columns} loading={query.isLoading}
            searchable={false} pageSize={20} emptyMessage="No matching audit entries."
            serverPage={{ index: page, count: query.data?.totalPages ?? 0, total: query.data?.totalElements ?? 0, onChange: setPage }} />}
      <DetailDrawer open={Boolean(selected)} title={selected?.action ?? "Audit entry"}
        subtitle={formatDateTime(selected?.createdAt)} onClose={() => setSelected(null)}>
        {selected && (
          <div className="space-y-4 break-words text-sm">
            <p>Resource: {humanizeToken(selected.resourceType)} · {auditResourceLabel(selected, invitationLabels)}</p>
            <p>Actor: {auditActorLabel(selected, memberLabels)}</p>
            {(["oldValues", "newValues"] as const).map((field) => (
              <div key={field}>
                <h3 className="mb-2 font-medium">{field === "oldValues" ? "Before" : "After"}</h3>
                <pre className="whitespace-pre-wrap rounded-lg bg-slate-50 p-3 text-xs">{JSON.stringify(selected[field] ?? null, null, 2)}</pre>
              </div>
            ))}
          </div>
        )}
      </DetailDrawer>
    </div>
  );
}

function auditActorLabel(entry: AuditLogEntry, members: Map<string, string>) {
  if (!entry.actorUserId) return "System";
  return members.get(entry.actorUserId) ?? "Staff member";
}

function auditResourceLabel(entry: AuditLogEntry, invitations: Map<string, string>) {
  if (entry.resourceId && invitations.has(entry.resourceId)) return invitations.get(entry.resourceId)!;
  if (entry.resourceLabel?.trim()) return entry.resourceLabel;
  const values = { ...entry.oldValues, ...entry.newValues };
  for (const key of ["inviteeName", "fullName", "name", "customerNumber", "connectionNumber", "accountNumber", "invoiceNumber", "code", "phoneE164", "phone"]) {
    const value = values[key];
    if (typeof value === "string" && value.trim()) return value;
  }
  return humanizeToken(entry.resourceType);
}

function humanizeToken(value: string) {
  return value.toLowerCase().split("_").map((part) => part.charAt(0).toUpperCase() + part.slice(1)).join(" ");
}
