"use client";

import {
  AuditTimeline,
  ConfirmationDialog,
  DataTable,
  DetailDrawer,
  DynamicForm,
  ErrorAlert,
  PageHeader,
  StatisticsCard,
  StatusBadge,
  type DynamicFieldConfig,
  type TimelineEvent,
} from "@/components/shared";
import {
  acknowledgeAlert,
  assignAlert,
  escalateAlert,
  getAlertHistory,
  listAlerts,
  raiseAlert,
  resolveAlert,
  type AlertHistoryEntry,
  type OperationalAlert,
} from "@/lib/api/alerts";
import { TenantAccess } from "@/components/shared/tenant-access";
import { listTenantMembers } from "@/lib/api/roles";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { BellRing, Plus } from "lucide-react";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { z } from "zod";

const raiseAlertSchema = z.object({
  alertType: z.enum(["POTENTIAL_LEAK", "HIGH_CONSUMPTION", "DEVICE_OFFLINE", "LOW_STOCK", "OPERATIONAL"]),
  severity: z.enum(["LOW", "MEDIUM", "HIGH", "CRITICAL"]),
  title: z.string().trim().min(2, "Title is required").max(200),
  description: z.string().max(1000).optional(),
});

function generatedDedupeKey(alertType: string, title: string) {
  const slug = title.trim().toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
  return `${alertType.toLowerCase()}:${slug || "alert"}`.slice(0, 150);
}

export default function AlertsAdminPage() {
  const params = useSearchParams();
  const status = params.get("status") === "OPEN" ? "OPEN" : "";
  return (
    <TenantAccess permission={Permission.alertRead}>
      {(id) => <Alerts key={status} tenantId={id} initialStatus={status} />}
    </TenantAccess>
  );
}

function Alerts({ tenantId, initialStatus }: { tenantId: string; initialStatus: string }) {
  const { can } = useTenantPermissions(tenantId);
  const queryClient = useQueryClient();

  const [page, setPage] = useState(0);
  const [statusFilter, setStatusFilter] = useState(initialStatus);
  const [severityFilter, setSeverityFilter] = useState("");
  const [createOpen, setCreateOpen] = useState(false);
  const [resolveTarget, setResolveTarget] = useState<OperationalAlert | null>(null);
  const [assignTarget, setAssignTarget] = useState<OperationalAlert | null>(null);
  const [historyDrawer, setHistoryDrawer] = useState<{
    alert: OperationalAlert;
    entries: AlertHistoryEntry[];
  } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canCreate = can(Permission.alertCreate);
  const canManage = can(Permission.alertManage);

  const alertsQuery = useQuery({
    queryKey: ["alerts", tenantId, statusFilter, severityFilter, page],
    queryFn: () => listAlerts(tenantId, statusFilter, severityFilter, page, 20),
    retry: false,
  });

  const alerts = alertsQuery.data?.content ?? [];
  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
    enabled: canManage,
  });

  async function refreshAlerts() {
    setError(null);
    await Promise.all(["alerts", "open-alerts-bell", "dashboard-indicators", "national-indicators"].map(
      (key) => queryClient.invalidateQueries({ queryKey: [key, tenantId] }),
    ));
  }

  const raiseMutation = useMutation({
    mutationFn: (values: z.infer<typeof raiseAlertSchema>) =>
      raiseAlert(tenantId, {
        alertType: values.alertType,
        severity: values.severity,
        title: values.title,
        dedupeKey: generatedDedupeKey(values.alertType, values.title),
        description: values.description?.trim() || undefined,
      }),
    onSuccess: async () => {
      setCreateOpen(false);
      await refreshAlerts();
    },
  });

  const ackMutation = useMutation({
    mutationFn: (id: string) => acknowledgeAlert(tenantId, id),
    onSuccess: refreshAlerts,
    onError: () => setError("Could not acknowledge the alert."),
  });

  const escalateMutation = useMutation({
    mutationFn: (id: string) => escalateAlert(tenantId, id, "Escalated by operator"),
    onSuccess: refreshAlerts,
    onError: () => setError("Could not escalate the alert."),
  });

  const assignMutation = useMutation({
    mutationFn: ({ id, assignedToUserId }: { id: string; assignedToUserId: string }) =>
      assignAlert(tenantId, id, assignedToUserId),
    onSuccess: async () => {
      setAssignTarget(null);
      await refreshAlerts();
    },
  });

  const resolveMutation = useMutation({
    mutationFn: ({ id, notes }: { id: string; notes: string }) => resolveAlert(tenantId, id, notes),
    onSuccess: async () => {
      setResolveTarget(null);
      await refreshAlerts();
    },
  });

  async function openHistory(alert: OperationalAlert) {
    setError(null);
    try {
      const entries = await getAlertHistory(tenantId, alert.id);
      setHistoryDrawer({ alert, entries });
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load alert history");
    }
  }

  const columns: ColumnDef<OperationalAlert, unknown>[] = [
    {
      accessorKey: "title",
      header: "Alert",
      cell: ({ row }) => (
        <div>
          <p className="font-medium text-slate-900">{row.original.title}</p>
          <p className="font-mono text-[11px] text-slate-500">
            {row.original.alertType} · ×{row.original.occurrenceCount}
          </p>
        </div>
      ),
    },
    {
      accessorKey: "severity",
      header: "Severity",
      cell: ({ row }) => <StatusBadge status={row.original.severity} />,
    },
    {
      accessorKey: "status",
      header: "Status",
      cell: ({ row }) => <StatusBadge status={row.original.status} />,
    },
    {
      accessorKey: "lastOccurredAt",
      header: "Last Seen",
      cell: ({ row }) => (
        <span className="text-xs text-slate-600">{formatDateTime(row.original.lastOccurredAt)}</span>
      ),
    },
    {
      id: "actions",
      header: "Actions",
      enableSorting: false,
      cell: ({ row }) => {
        const alert = row.original;
        return (
          <div className="flex flex-wrap gap-2 text-xs">
            <button
              type="button"
              onClick={() => void openHistory(alert)}
              className="text-sky-700 hover:underline"
            >
              History
            </button>
            {canManage && alert.status !== "RESOLVED" ? (
              <>
                <button
                  type="button"
                  onClick={() => setAssignTarget(alert)}
                  className="text-sky-700 hover:underline"
                >
                  Assign
                </button>
                {alert.status === "OPEN" ? (
                  <button
                    type="button"
                    onClick={() => ackMutation.mutate(alert.id)}
                    disabled={ackMutation.isPending || escalateMutation.isPending}
                    className="text-amber-700 hover:underline"
                  >
                    Acknowledge
                  </button>
                ) : null}
                {alert.status !== "ESCALATED" ? (
                  <button
                    type="button"
                    onClick={() => escalateMutation.mutate(alert.id)}
                    disabled={ackMutation.isPending || escalateMutation.isPending}
                    className="text-rose-700 hover:underline"
                  >
                    Escalate
                  </button>
                ) : null}
                <button
                  type="button"
                  onClick={() => setResolveTarget(alert)}
                  className="text-emerald-700 hover:underline"
                >
                  Resolve
                </button>
              </>
            ) : null}
          </div>
        );
      },
    },
  ];

  const raiseFields: DynamicFieldConfig<keyof z.infer<typeof raiseAlertSchema>>[] = [
    {
      name: "alertType",
      label: "Alert Type",
      type: "select",
      options: [
        { value: "POTENTIAL_LEAK", label: "Potential Leak" },
        { value: "HIGH_CONSUMPTION", label: "High Consumption" },
        { value: "DEVICE_OFFLINE", label: "Device Offline" },
        { value: "LOW_STOCK", label: "Low Stock" },
        { value: "OPERATIONAL", label: "Operational" },
      ],
    },
    {
      name: "severity",
      label: "Severity",
      type: "select",
      options: [
        { value: "LOW", label: "LOW" },
        { value: "MEDIUM", label: "MEDIUM" },
        { value: "HIGH", label: "HIGH" },
        { value: "CRITICAL", label: "CRITICAL" },
      ],
    },
    { name: "title", label: "Title", type: "text", colSpan: 2, placeholder: "Brief summary" },
    { name: "description", label: "Description", type: "textarea", colSpan: 2 },
  ];

  const timelineEvents: TimelineEvent[] = (historyDrawer?.entries ?? []).map((entry) => ({
    id: entry.id,
    timestamp: entry.createdAt,
    title: entry.action,
    status: entry.toStatus,
    detail: entry.notes,
  }));

  return (
    <div className="space-y-6">
      <PageHeader
        title="Operational Alerts"
        description="Review telemetry, leak and operational alerts, then track how each was handled."
        actions={canCreate && (
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-md bg-sky-700 px-3 py-2 text-sm font-medium text-white hover:bg-sky-800"
          >
            <Plus className="h-4 w-4" />
            Raise Alert
          </button>
        )}
      />

      <ErrorAlert message={error} />
      {alertsQuery.isError && <ErrorAlert message="Could not load alerts." onRetry={() => void alertsQuery.refetch()} />}
      {alertsQuery.isSuccess && (
          <div className="grid gap-4 sm:grid-cols-3">
            <StatisticsCard
              label="Matching alerts"
              value={alertsQuery.data.totalElements}
              icon={<BellRing className="h-4 w-4" />}
            />
            <StatisticsCard
              label="Open on this page"
              value={alerts.filter((a) => a.status === "OPEN").length}
              tone="amber"
            />
            <StatisticsCard
              label="Critical / high on this page"
              value={alerts.filter((a) => a.severity === "CRITICAL" || a.severity === "HIGH").length}
              tone="rose"
            />
          </div>
      )}
          <DataTable
            data={alertsQuery.isError ? [] : alerts}
            columns={columns}
            loading={alertsQuery.isLoading}
            serverPage={{ index: page, count: alertsQuery.data?.totalPages ?? 0, total: alertsQuery.data?.totalElements ?? 0, onChange: setPage }}
            pageSize={20}
            emptyMessage={alertsQuery.isError ? "Results unavailable." : "No matching alerts."}
            searchable
            toolbarExtra={
              <>
                <select
                  value={statusFilter}
                  aria-label="Alert status"
                  onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }}
                  className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                >
                  <option value="">All statuses</option>
                  <option value="OPEN">OPEN</option>
                  <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
                  <option value="ESCALATED">ESCALATED</option>
                  <option value="RESOLVED">RESOLVED</option>
                </select>
                <select
                  value={severityFilter}
                  aria-label="Alert severity"
                  onChange={(e) => { setPage(0); setSeverityFilter(e.target.value); }}
                  className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                >
                  <option value="">All severities</option>
                  <option value="CRITICAL">CRITICAL</option>
                  <option value="HIGH">HIGH</option>
                  <option value="MEDIUM">MEDIUM</option>
                  <option value="LOW">LOW</option>
                </select>
              </>
            }
          />

      <DetailDrawer
        open={canCreate && createOpen}
        title="Raise Operational Alert"
        onClose={() => setCreateOpen(false)}
      >
        <DynamicForm
          schema={raiseAlertSchema}
          fields={raiseFields}
          defaultValues={{ alertType: "POTENTIAL_LEAK", severity: "HIGH" }}
          onSubmit={async (values) => {
            await raiseMutation.mutateAsync(values).catch(() => undefined);
          }}
          busy={raiseMutation.isPending}
          error={raiseMutation.error?.message ?? null}
          submitLabel="Raise Alert"
        />
      </DetailDrawer>

      <DetailDrawer
        open={Boolean(historyDrawer)}
        title={historyDrawer ? historyDrawer.alert.title : "Alert History"}
        subtitle={historyDrawer?.alert.alertType}
        onClose={() => setHistoryDrawer(null)}
      >
        <AuditTimeline events={timelineEvents} />
      </DetailDrawer>

      <DetailDrawer
        open={canManage && Boolean(assignTarget)}
        title="Assign alert"
        subtitle={assignTarget?.title}
        onClose={() => { if (!assignMutation.isPending) setAssignTarget(null); }}
      >
        <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
        {members.data?.length ? (
          <DynamicForm
            schema={z.object({ assignedToUserId: z.string().min(1, "Choose a staff member.") })}
            fields={[{
              name: "assignedToUserId", label: "Staff member", type: "select", colSpan: 2,
              options: members.data.map((member) => ({
                value: member.id, label: member.fullName || member.email || member.id,
              })),
            }]}
            busy={assignMutation.isPending}
            error={assignMutation.error?.message ?? null}
            submitLabel="Assign"
            onSubmit={(values) => {
              if (assignTarget) assignMutation.mutate({ id: assignTarget.id, assignedToUserId: values.assignedToUserId });
            }}
          />
        ) : members.isSuccess ? <p className="text-sm text-slate-600">No tenant members available.</p> : null}
      </DetailDrawer>

      <ConfirmationDialog
        key={resolveTarget?.id}
        open={canManage && Boolean(resolveTarget)}
        error={resolveMutation.error?.message}
        title="Resolve Alert"
        description={`Mark "${resolveTarget?.title ?? ""}" as resolved.`}
        confirmLabel="Resolve"
        requireReason
        reasonLabel="Resolution notes"
        busy={resolveMutation.isPending}
        onCancel={() => { resolveMutation.reset(); setResolveTarget(null); }}
        onConfirm={(notes) => {
          if (resolveTarget && notes) {
            resolveMutation.mutate({ id: resolveTarget.id, notes });
          }
        }}
      />
    </div>
  );
}
