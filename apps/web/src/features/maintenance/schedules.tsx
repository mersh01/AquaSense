import { AuditTimeline, ConfirmationDialog, DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  generatePreventiveWorkOrder, listPreventiveDueTasks, listPreventiveOverdueReport, listPreventiveSchedules,
  updatePreventiveScheduleStatus, type PreventiveSchedule,
} from "@/lib/api/maintenance";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { NewVisit } from "./new-visit";

export function Schedules({ tenantId, manage, connections }: {
  tenantId: string; manage: boolean; connections: boolean;
}) {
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
        return "Schedule updated.";
      }
      const order = await generatePreventiveWorkOrder(tenantId, task.id);
      return `Generated work order ${order.id}.`;
    },
    onSuccess: async () => {
      await client.invalidateQueries({ queryKey: ["maintenance", tenantId] });
      setChange(null);
    },
  });
  const total = schedules.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Preventive tasks due</h2>
      {!change && <ErrorAlert message={action.error?.message} />}
      <SuccessBanner message={action.data} />
      {due.error ? <ErrorAlert message={due.error.message} onRetry={() => void due.refetch()} /> : (
        <DataTable data={due.data?.schedules ?? []} loading={due.isPending} emptyMessage="No matching due tasks."
          searchPlaceholder="Filter due tasks" columns={[
            { accessorKey: "title", header: "Title" },
            { accessorKey: "nextDueAt", header: "Due", cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { id: "generate", header: "Work order", cell: ({ row }) => row.original.openWorkOrderId ?? (manage && (
              <button className="control" disabled={action.isPending}
                onClick={() => action.mutate({ task: row.original, operation: "generate" })}>Generate work order</button>
            )) },
          ]} />
      )}
      <h2 className="font-semibold">Overdue preventive report</h2>
      {overdue.error ? <ErrorAlert message={overdue.error.message} onRetry={() => void overdue.refetch()} /> : (
        <DataTable data={overdue.data?.schedules ?? []} loading={overdue.isPending} emptyMessage="No overdue schedules."
          searchPlaceholder="Filter overdue schedules" columns={[
            { accessorKey: "title", header: "Title" },
            { accessorKey: "nextDueAt", header: "Was due", cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          ]} />
      )}
      <h2 className="font-semibold">Preventive schedules</h2>
      {manage && connections && <NewVisit tenantId={tenantId} kind="schedule" />}
      {schedules.error ? <ErrorAlert message={schedules.error.message} onRetry={() => void schedules.refetch()} /> : (
        <DataTable data={schedules.data?.content ?? []} loading={schedules.isPending}
          searchPlaceholder="Filter this page of schedules" pageSize={20}
          serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "title", header: "Schedule" }, { accessorKey: "intervalDays", header: "Interval (days)" },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { accessorKey: "nextDueAt", header: "Next due", cell: ({ row }) => formatDateTime(row.original.nextDueAt) },
            { id: "history", header: "History", cell: ({ row: { original: task } }) => (
              <details>
                <summary className="cursor-pointer text-sky-800">Milestones</summary>
                <AuditTimeline events={[
                  { id: "created", title: "Created", timestamp: task.createdAt },
                  ...(task.lastCompletedAt ? [{ id: "completed", title: "Last completed", timestamp: task.lastCompletedAt }] : []),
                ]} />
              </details>
            ) },
            { id: "manage", header: "", cell: ({ row }) => manage && (
              <button className="control" disabled={action.isPending || Boolean(row.original.openWorkOrderId)}
                title={row.original.openWorkOrderId ? "Close the open work order first" : undefined}
                onClick={() => { action.reset(); setChange(row.original); }}>
                {row.original.status === "ACTIVE" ? "Deactivate" : "Activate"}
              </button>
            ) },
          ]} />
      )}
      {manage && change && (
        <ConfirmationDialog open title={`${change.status === "ACTIVE" ? "Deactivate" : "Activate"} schedule?`}
          description={change.title} busy={action.isPending} error={action.error?.message}
          onConfirm={() => action.mutate({ task: change, operation: "status" })}
          onCancel={() => { action.reset(); setChange(null); }} />
      )}
    </section>
  );
}
