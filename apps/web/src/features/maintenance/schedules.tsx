"use client";

import { AuditTimeline, ConfirmationDialog, DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  generatePreventiveWorkOrder, listPreventiveDueTasks, listPreventiveOverdueReport, listPreventiveSchedules,
  updatePreventiveScheduleStatus, type PreventiveSchedule,
} from "@/lib/api/maintenance";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { NewVisit } from "./new-visit";

export function Schedules({ tenantId, manage, connections }: {
  tenantId: string; manage: boolean; connections: boolean;
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [change, setChange] = useState<PreventiveSchedule | null>(null);
  const schedules = useQuery({
    queryKey: ["maintenance", tenantId, "schedules", page],
    queryFn: () => listPreventiveSchedules(tenantId, page),
  });
  const due = useQuery({
    queryKey: ["maintenance", tenantId, "due"], queryFn: () => listPreventiveDueTasks(tenantId),
  });
  const overdue = useQuery({
    queryKey: ["maintenance", tenantId, "overdue"], queryFn: () => listPreventiveOverdueReport(tenantId),
  });
  const action = useMutation({
    mutationFn: async ({ task, operation }: { task: PreventiveSchedule; operation: "status" | "generate" }) => {
      if (operation === "status") {
        await updatePreventiveScheduleStatus(tenantId, task.id, task.status === "ACTIVE" ? "INACTIVE" : "ACTIVE");
        return t("maintenance.scheduleUpdated");
      }
      await generatePreventiveWorkOrder(tenantId, task.id);
      return t("maintenance.generatedWorkOrder");
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["maintenance", tenantId] });
      setChange(null);
    },
  });
  const total = schedules.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">{t("maintenance.preventiveTasksDue")}</h2>
      {!change && <ErrorAlert message={action.error?.message} />}
      <SuccessBanner message={action.data} />
      {due.error ? <ErrorAlert message={due.error.message} onRetry={() => void due.refetch()} /> : (
        <DataTable data={due.data?.schedules ?? []} loading={due.isPending} emptyMessage={t("maintenance.noMatchingDueTasks")}
          searchPlaceholder={t("maintenance.filterDueTasks")} columns={[
            { accessorKey: "title", header: t("common.title") },
            { accessorKey: "nextDueAt", header: t("maintenance.due"), cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { id: "generate", header: t("maintenance.workOrder"), cell: ({ row }) => row.original.openWorkOrderId ? t("common.open") : (manage && (
              <button className="control" disabled={action.isPending}
                onClick={() => action.mutate({ task: row.original, operation: "generate" })}>{t("maintenance.generateWorkOrder")}</button>
            )) },
          ]} />
      )}
      <h2 className="font-semibold">{t("maintenance.overdueReport")}</h2>
      {overdue.error ? <ErrorAlert message={overdue.error.message} onRetry={() => void overdue.refetch()} /> : (
        <DataTable data={overdue.data?.schedules ?? []} loading={overdue.isPending} emptyMessage={t("maintenance.noOverdueSchedules")}
          searchPlaceholder={t("maintenance.filterOverdue")} columns={[
            { accessorKey: "title", header: t("common.title") },
            { accessorKey: "nextDueAt", header: t("maintenance.wasDue"), cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          ]} />
      )}
      <h2 className="font-semibold">{t("maintenance.preventiveSchedules")}</h2>
      {manage && connections && <NewVisit tenantId={tenantId} kind="schedule" />}
      {schedules.error ? <ErrorAlert message={schedules.error.message} onRetry={() => void schedules.refetch()} /> : (
        <DataTable data={schedules.data?.content ?? []} loading={schedules.isPending}
          searchPlaceholder={t("maintenance.filterSchedules")} pageSize={20}
          serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "title", header: t("maintenance.schedule") }, { accessorKey: "intervalDays", header: t("maintenance.intervalDays") },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { accessorKey: "nextDueAt", header: t("maintenance.nextDue"), cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { id: "history", header: t("maintenance.history"), cell: ({ row: { original: task } }) => (
              <details>
                <summary className="cursor-pointer text-sky-800">{t("maintenance.milestones")}</summary>
                <AuditTimeline events={[
                  { id: "created", title: t("common.created"), timestamp: task.createdAt },
                  ...(task.lastCompletedAt ? [{ id: "completed", title: t("maintenance.lastCompleted"), timestamp: task.lastCompletedAt }] : []),
                ]} />
              </details>
            ) },
            { id: "manage", header: "", cell: ({ row }) => manage && (
              <button className="control" disabled={action.isPending || Boolean(row.original.openWorkOrderId)}
                title={row.original.openWorkOrderId ? t("maintenance.closeOpenWorkOrderFirst") : undefined}
                onClick={() => { action.reset(); setChange(row.original); }}>
                {row.original.status === "ACTIVE" ? t("maintenance.deactivate") : t("maintenance.activate")}
              </button>
            ) },
          ]} />
      )}
      {manage && change && (
        <ConfirmationDialog open title={change.status === "ACTIVE" ? t("maintenance.deactivateSchedule") : t("maintenance.activateSchedule")}
          description={change.title} busy={action.isPending} error={action.error?.message}
          onConfirm={() => action.mutate({ task: change, operation: "status" })}
          onCancel={() => { action.reset(); setChange(null); }} />
      )}
    </section>
  );
}
