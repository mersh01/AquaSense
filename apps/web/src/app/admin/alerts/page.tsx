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
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { BellRing, Plus } from "lucide-react";
import { useTranslations } from "next-intl";
import { useSearchParams } from "next/navigation";
import { useState } from "react";
import { z } from "zod";

type Translate = (key: string, values?: Record<string, string | number>) => string;

function raiseAlertSchema(t: Translate) {
  return z.object({
    alertType: z.enum(["POTENTIAL_LEAK", "HIGH_CONSUMPTION", "DEVICE_OFFLINE", "LOW_STOCK", "OPERATIONAL"]),
    severity: z.enum(["LOW", "MEDIUM", "HIGH", "CRITICAL"]),
    title: z.string().trim().min(2, t("alerts.titleRequired")).max(200),
    description: z.string().max(1000).optional(),
  });
}

function generatedDedupeKey(alertType: string, title: string) {
  const slug = title.trim().toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
  return `${alertType.toLowerCase()}:${slug || "alert"}`.slice(0, 150);
}

const ALERT_TYPE_KEYS: Record<string, string> = {
  POTENTIAL_LEAK: "alerts.typePotentialLeak",
  HIGH_CONSUMPTION: "alerts.typeHighConsumption",
  DEVICE_OFFLINE: "alerts.typeDeviceOffline",
  LOW_STOCK: "alerts.typeLowStock",
  OPERATIONAL: "alerts.typeOperational",
};
const SEVERITY_KEYS: Record<string, string> = {
  LOW: "alerts.severityLow", MEDIUM: "alerts.severityMedium", HIGH: "alerts.severityHigh", CRITICAL: "alerts.severityCritical",
};
const STATUS_KEYS: Record<string, string> = {
  OPEN: "alerts.statusOpen", ACKNOWLEDGED: "alerts.statusAcknowledged", ESCALATED: "alerts.statusEscalated", RESOLVED: "alerts.statusResolved",
};
function alertTypeLabel(value: string, t: Translate) { return ALERT_TYPE_KEYS[value] ? t(ALERT_TYPE_KEYS[value]) : value; }
function severityLabel(value: string, t: Translate) { return SEVERITY_KEYS[value] ? t(SEVERITY_KEYS[value]) : value; }
function alertStatusLabel(value: string, t: Translate) { return STATUS_KEYS[value] ? t(STATUS_KEYS[value]) : value; }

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
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
    mutationFn: (values: z.infer<ReturnType<typeof raiseAlertSchema>>) =>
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
    onError: () => setError(t("alerts.couldNotAck")),
  });

  const escalateMutation = useMutation({
    mutationFn: (id: string) => escalateAlert(tenantId, id, "Escalated by operator"),
    onSuccess: async () => {
      setEscalateTarget(null);
      await refreshAlerts();
    },
    onError: () => setError(t("alerts.couldNotEscalate")),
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
      setError(e instanceof Error ? e.message : t("alerts.failedHistory"));
    }
  }

  const columns: ColumnDef<OperationalAlert, unknown>[] = [
    {
      accessorKey: "title",
      header: t("alerts.alert"),
      cell: ({ row }) => (
        <div>
          <p className="font-medium text-slate-900">{row.original.title}</p>
          <p className="text-[11px] text-slate-500">
            {alertTypeLabel(row.original.alertType, t)}
            {row.original.sourceLabel ? ` · ${row.original.sourceLabel}` : ""}
            {` · ×${row.original.occurrenceCount}`}
          </p>
        </div>
      ),
    },
    {
      accessorKey: "severity",
      header: t("alerts.severity"),
      cell: ({ row }) => <StatusBadge status={severityLabel(row.original.severity, t)} />,
    },
    {
      accessorKey: "status",
      header: t("common.status"),
      cell: ({ row }) => <StatusBadge status={alertStatusLabel(row.original.status, t)} />,
    },
    {
      accessorKey: "lastOccurredAt",
      header: t("alerts.lastSeen"),
      cell: ({ row }) => (
        <span className="text-xs text-slate-600">{formatDateTime(row.original.lastOccurredAt)}</span>
      ),
    },
    {
      id: "actions",
      header: t("common.actions"),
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
              {t("alerts.history")}
            </button>
            {canManage && alert.status !== "RESOLVED" ? (
              <>
                <button
                  type="button"
                  onClick={() => setAssignTarget(alert)}
                  className="text-sky-700 hover:underline"
                >
                  {t("alerts.assign")}
                </button>
                {alert.status === "OPEN" ? (
                  <button
                    type="button"
                    onClick={() => ackMutation.mutate(alert.id)}
                    disabled={ackMutation.isPending || escalateMutation.isPending}
                    className="text-amber-700 hover:underline"
                  >
                    {t("alerts.acknowledge")}
                  </button>
                ) : null}
                {alert.status !== "ESCALATED" ? (
                  <button
                    type="button"
                    onClick={() => setEscalateTarget(alert)}
                    disabled={ackMutation.isPending || escalateMutation.isPending}
                    className="text-rose-700 hover:underline"
                  >
                    {t("alerts.escalate")}
                  </button>
                ) : null}
                <button
                  type="button"
                  onClick={() => setResolveTarget(alert)}
                  className="text-emerald-700 hover:underline"
                >
                  {t("alerts.resolve")}
                </button>
              </>
            ) : null}
          </div>
        );
      },
    },
  ];

  const raiseFields: DynamicFieldConfig<keyof z.infer<ReturnType<typeof raiseAlertSchema>>>[] = [
    {
      name: "alertType",
      label: t("alerts.alertType"),
      type: "select",
      options: [
        { value: "POTENTIAL_LEAK", label: t("alerts.typePotentialLeakOption") },
        { value: "HIGH_CONSUMPTION", label: t("alerts.typeHighConsumptionOption") },
        { value: "DEVICE_OFFLINE", label: t("alerts.typeDeviceOfflineOption") },
        { value: "LOW_STOCK", label: t("alerts.typeLowStockOption") },
        { value: "OPERATIONAL", label: t("alerts.typeOperational") },
      ],
    },
    {
      name: "severity",
      label: t("alerts.severity"),
      type: "select",
      options: [
        { value: "LOW", label: t("alerts.severityLow") },
        { value: "MEDIUM", label: t("alerts.severityMedium") },
        { value: "HIGH", label: t("alerts.severityHigh") },
        { value: "CRITICAL", label: t("alerts.severityCritical") },
      ],
    },
    { name: "title", label: t("common.title"), type: "text", colSpan: 2, placeholder: t("alerts.briefSummary") },
    { name: "description", label: t("common.description"), type: "textarea", colSpan: 2 },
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
        title={t("alerts.operationalTitle")}
        actions={canCreate && (
          <button
            type="button"
            onClick={() => setCreateOpen(true)}
            className="inline-flex items-center gap-1.5 rounded-md bg-sky-700 px-3 py-2 text-sm font-medium text-white hover:bg-sky-800"
          >
            <Plus className="h-4 w-4" />
            {t("alerts.raiseAlert")}
          </button>
        )}
      />

      <ErrorAlert message={error} />
      {alertsQuery.isError && <ErrorAlert message={t("alerts.couldNotLoad")} onRetry={() => void alertsQuery.refetch()} />}
      {alertsQuery.isSuccess && (
          <div className="grid gap-4 sm:grid-cols-3">
            <StatisticsCard
              label={t("alerts.matchingAlerts")}
              value={alertsQuery.data.totalElements}
              icon={<BellRing className="h-4 w-4" />}
            />
            <StatisticsCard
              label={t("alerts.openOnPage")}
              value={alerts.filter((a) => a.status === "OPEN").length}
              tone="amber"
            />
            <StatisticsCard
              label={t("alerts.criticalHighOnPage")}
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
            emptyMessage={alertsQuery.isError ? t("alerts.resultsUnavailable") : t("alerts.noMatching")}
            searchable
            toolbarExtra={
              <>
                <select
                  value={statusFilter}
                  aria-label={t("alerts.alertStatus")}
                  onChange={(e) => { setPage(0); setStatusFilter(e.target.value); }}
                  className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                >
                  <option value="">{t("common.allStatuses")}</option>
                  <option value="OPEN">{t("alerts.statusOpen")}</option>
                  <option value="ACKNOWLEDGED">{t("alerts.statusAcknowledged")}</option>
                  <option value="ESCALATED">{t("alerts.statusEscalated")}</option>
                  <option value="RESOLVED">{t("alerts.statusResolved")}</option>
                </select>
                <select
                  value={severityFilter}
                  aria-label={t("alerts.alertSeverity")}
                  onChange={(e) => { setPage(0); setSeverityFilter(e.target.value); }}
                  className="rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs"
                >
                  <option value="">{t("alerts.allSeverities")}</option>
                  <option value="CRITICAL">{t("alerts.severityCritical")}</option>
                  <option value="HIGH">{t("alerts.severityHigh")}</option>
                  <option value="MEDIUM">{t("alerts.severityMedium")}</option>
                  <option value="LOW">{t("alerts.severityLow")}</option>
                </select>
              </>
            }
          />

      <DetailDrawer
        open={canCreate && createOpen}
        title={t("alerts.raiseDrawer")}
        onClose={() => setCreateOpen(false)}
      >
        <div className="mb-4 space-y-3">
          {canReadDevices && (
            <SearchableSelect value={deviceId} disabled={raiseMutation.isPending || Boolean(connectionId)}
              placeholder={t("alerts.deviceOptional")} searchPlaceholder={t("alerts.searchDevices")}
              onSearch={setDeviceSearch} loading={devices.isFetching} error={devices.error?.message}
              selectedOption={deviceOption} emptyMessage={t("alerts.noDevicesMatch")}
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
              placeholder={t("alerts.connectionOptional")} searchPlaceholder={t("alerts.searchConnections")}
              onSearch={setConnectionSearch} loading={connections.isFetching} error={connections.error?.message}
              selectedOption={connectionOption} emptyMessage={t("alerts.noConnectionsMatch")}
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
          schema={raiseAlertSchema(t)}
          fields={raiseFields}
          defaultValues={{ alertType: "POTENTIAL_LEAK", severity: "HIGH" }}
          onSubmit={async (values) => {
            await raiseMutation.mutateAsync(values).catch(() => undefined);
          }}
          busy={raiseMutation.isPending}
          error={raiseMutation.error?.message ?? null}
          submitLabel={t("alerts.raiseAlert")}
        />
      </DetailDrawer>

      <DetailDrawer
        open={Boolean(historyDrawer)}
        title={historyDrawer ? historyDrawer.alert.title : t("alerts.alertHistory")}
        subtitle={historyDrawer ? alertTypeLabel(historyDrawer.alert.alertType, t) : undefined}
        onClose={() => setHistoryDrawer(null)}
      >
        <AuditTimeline events={timelineEvents} />
      </DetailDrawer>

      <DetailDrawer
        open={canManage && Boolean(assignTarget)}
        title={t("alerts.assignAlert")}
        subtitle={assignTarget?.title}
        onClose={() => { if (!assignMutation.isPending) setAssignTarget(null); }}
      >
        <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
        {members.data?.length ? (
          <DynamicForm
            schema={z.object({ assignedToUserId: z.string().min(1, t("alerts.chooseStaff")) })}
            fields={[{
              name: "assignedToUserId", label: t("common.staffMember"), type: "select", colSpan: 2,
              options: members.data.map((member) => ({
                value: member.id, label: member.fullName || member.email || t("common.staffMember"),
              })),
            }]}
            busy={assignMutation.isPending}
            error={assignMutation.error?.message ?? null}
            submitLabel={t("alerts.assign")}
            onSubmit={(values) => {
              if (assignTarget) assignMutation.mutate({ id: assignTarget.id, assignedToUserId: values.assignedToUserId });
            }}
          />
        ) : members.isSuccess ? <p className="text-sm text-slate-600">{t("alerts.noMembers")}</p> : null}
      </DetailDrawer>

      <ConfirmationDialog
        open={canManage && Boolean(escalateTarget)}
        title={t("alerts.escalateTitle")}
        description={escalateTarget?.title ?? ""}
        confirmLabel={t("alerts.escalate")}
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
        title={t("alerts.resolveTitle")}
        description={t("alerts.markResolved", { title: resolveTarget?.title ?? "" })}
        confirmLabel={t("alerts.resolve")}
        requireReason
        reasonLabel={t("alerts.resolutionNotes")}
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
