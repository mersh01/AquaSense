"use client";

import {
  AuditTimeline,
  ConfirmationDialog,
  DataTable,
  DetailDrawer,
  DynamicForm,
  ErrorAlert,
  PageHeader,
  SearchableSelect,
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
import { listConnections } from "@/lib/api/connections";
import { listDevices } from "@/lib/api/devices";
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

const ALERT_TYPE_LABELS: Record<string, string> = {
  POTENTIAL_LEAK: "Potential leak",
  HIGH_CONSUMPTION: "High consumption",
  DEVICE_OFFLINE: "Device offline",
  LOW_STOCK: "Low stock",
  OPERATIONAL: "Operational",
};
const SEVERITY_LABELS: Record<string, string> = {
  LOW: "Low", MEDIUM: "Medium", HIGH: "High", CRITICAL: "Critical",
};
const STATUS_LABELS: Record<string, string> = {
  OPEN: "Open", ACKNOWLEDGED: "Acknowledged", ESCALATED: "Escalated", RESOLVED: "Resolved",
};
function alertTypeLabel(value: string) { return ALERT_TYPE_LABELS[value] ?? value; }
function severityLabel(value: string) { return SEVERITY_LABELS[value] ?? value; }
function alertStatusLabel(value: string) { return STATUS_LABELS[value] ?? value; }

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
  const [deviceSearch, setDeviceSearch] = useState("");
  const [connectionSearch, setConnectionSearch] = useState("");
  const [deviceId, setDeviceId] = useState<string | null>(null);
  const [deviceOption, setDeviceOption] = useState<{ value: string; label: string } | null>(null);
  const [connectionId, setConnectionId] = useState<string | null>(null);
  const [connectionOption, setConnectionOption] = useState<{ value: string; label: string } | null>(null);
  const [escalateTarget, setEscalateTarget] = useState<OperationalAlert | null>(null);
  const [resolveTarget, setResolveTarget] = useState<OperationalAlert | null>(null);
  const [assignTarget, setAssignTarget] = useState<OperationalAlert | null>(null);
  const [historyDrawer, setHistoryDrawer] = useState<{
    alert: OperationalAlert;
    entries: AlertHistoryEntry[];
  } | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canCreate = can(Permission.alertCreate);
  const canManage = can(Permission.alertManage);
  const canReadDevices = can(Permission.deviceRead);
  const canReadConnections = can(Permission.connectionRead);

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
  const devices = useQuery({
    queryKey: ["alert-devices", tenantId, deviceSearch],
    queryFn: () => listDevices(tenantId, 0, 50, deviceSearch),
    enabled: createOpen && canReadDevices,
  });
  const connections = useQuery({
    queryKey: ["alert-connections", tenantId, connectionSearch],
    queryFn: () => listConnections(tenantId, 0, 50, { q: connectionSearch }),
    enabled: createOpen && canReadConnections,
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
        deviceId: deviceId ?? undefined,
        serviceConnectionId: connectionId ?? undefined,
      }),
    onSuccess: async () => {
      setCreateOpen(false);
      setDeviceId(null);
      setConnectionId(null);
      setDeviceOption(null);
      setConnectionOption(null);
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
    onSuccess: async () => {
      setEscalateTarget(null);
      await refreshAlerts();
    },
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
          <p className="text-[11px] text-slate-500">
            {alertTypeLabel(row.original.alertType)}
            {row.original.sourceLabel ? ` · ${row.original.sourceLabel}` : ""}
            {` · ×${row.original.occurrenceCount}`}
          </p>
        </div>
      ),
    },
    {
      accessorKey: "severity",
      header: "Severity",
      cell: ({ row }) => <StatusBadge status={severityLabel(row.original.severity)} />,
    },
    {
      accessorKey: "status",
      header: "Status",
      cell: ({ row }) => <StatusBadge status={alertStatusLabel(row.original.status)} />,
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
                    onClick={() => setEscalateTarget(alert)}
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
        { value: "LOW", label: "Low" },
        { value: "MEDIUM", label: "Medium" },
        { value: "HIGH", label: "High" },
        { value: "CRITICAL", label: "Critical" },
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
                  <option value="OPEN">Open</option>
                  <option value="ACKNOWLEDGED">Acknowledged</option>
                  <option value="ESCALATED">Escalated</option>
                  <option value="RESOLVED">Resolved</option>
                </select>
                <select
                  value={severityFilter}
                  aria-label="Alert severity"
                  onChange={(e) => { setPage(0); setSeverityFilter(e.target.value); }}
                  className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                >
                  <option value="">All severities</option>
                  <option value="CRITICAL">Critical</option>
                  <option value="HIGH">High</option>
                  <option value="MEDIUM">Medium</option>
                  <option value="LOW">Low</option>
                </select>
              </>
            }
          />

      <DetailDrawer
        open={canCreate && createOpen}
        title="Raise Operational Alert"
        onClose={() => setCreateOpen(false)}
      >
        <div className="mb-4 space-y-3">
          {canReadDevices && (
            <SearchableSelect value={deviceId} disabled={raiseMutation.isPending || Boolean(connectionId)}
              placeholder="Device (optional)" searchPlaceholder="Search devices"
              onSearch={setDeviceSearch} loading={devices.isFetching} error={devices.error?.message}
              selectedOption={deviceOption} emptyMessage="No devices match"
              onChange={(id) => {
                setDeviceId(id);
                setDeviceOption(id ? (devices.data?.content ?? [])
                  .filter((device) => device.id === id)
                  .map((device) => ({ value: device.id, label: device.serialNumber }))[0] ?? deviceOption : null);
                if (id) { setConnectionId(null); setConnectionOption(null); }
              }}
              options={(devices.data?.content ?? []).map((device) => ({ value: device.id, label: device.serialNumber }))} />
          )}
          {canReadConnections && (
            <SearchableSelect value={connectionId} disabled={raiseMutation.isPending || Boolean(deviceId)}
              placeholder="Connection (optional)" searchPlaceholder="Search connections"
              onSearch={setConnectionSearch} loading={connections.isFetching} error={connections.error?.message}
              selectedOption={connectionOption} emptyMessage="No connections match"
              onChange={(id) => {
                setConnectionId(id);
                setConnectionOption(id ? (connections.data?.content ?? [])
                  .filter((connection) => connection.id === id)
                  .map((connection) => ({ value: connection.id, label: connection.connectionNumber }))[0] ?? connectionOption : null);
                if (id) { setDeviceId(null); setDeviceOption(null); }
              }}
              options={(connections.data?.content ?? []).map((connection) => ({
                value: connection.id, label: connection.connectionNumber, description: connection.serviceAddress ?? undefined,
              }))} />
          )}
        </div>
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
        subtitle={historyDrawer ? alertTypeLabel(historyDrawer.alert.alertType) : undefined}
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
                value: member.id, label: member.fullName || member.email || "Staff member",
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
        open={canManage && Boolean(escalateTarget)}
        title="Escalate alert?"
        description={escalateTarget?.title ?? ""}
        confirmLabel="Escalate"
        destructive
        busy={escalateMutation.isPending}
        error={escalateMutation.error?.message}
        onCancel={() => { escalateMutation.reset(); setEscalateTarget(null); }}
        onConfirm={() => { if (escalateTarget) escalateMutation.mutate(escalateTarget.id); }}
      />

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
