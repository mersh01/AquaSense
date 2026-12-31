import {
  AuditTimeline, DynamicForm, ErrorAlert, LoadingState, PageHeader, StatusBadge, SuccessBanner,
} from "@/components/shared";
import { syncWorkOrderToMap } from "@/lib/api/gis";
import {
  assignWorkOrderTechnician, getWorkOrder, listAssignableTechnicians, listWorkOrderStatusHistory,
  updateWorkOrderSiteLocation, updateWorkOrderStatus, type WorkOrder,
} from "@/lib/api/maintenance";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";
import { FieldEvidence } from "./field-evidence";
import { FieldReviewPanel } from "./field-review-panel";

export function WorkOrderDetail({ tenantId, id }: { tenantId: string; id: string }) {
  const { can, isFallback } = useTenantPermissions(tenantId);
  const result = useQuery({
    queryKey: ["maintenance", tenantId, "order", id], queryFn: () => getWorkOrder(tenantId, id),
  });
  const history = useQuery({
    queryKey: ["maintenance", tenantId, "history", id], queryFn: () => listWorkOrderStatusHistory(tenantId, id),
    enabled: result.isSuccess,
  });
  const order = result.data;
  const manage = can(Permission.maintenanceWorkOrderManage);
  return (
    <div className="space-y-6 break-words">
      <PageHeader title={order?.number ?? "Work order"} description={id} backHref="/admin/maintenance" backLabel="Maintenance"
        badge={order && <StatusBadge status={order.status} />} />
      {result.error ? <ErrorAlert message={result.error.message} onRetry={() => void result.refetch()} />
        : !order ? <LoadingState /> : (
          <>
            <dl className="panel grid gap-4 text-sm sm:grid-cols-2">
              {Object.entries({
                Number: order.number, Issue: order.issueType, Address: order.connectionAddress,
                Request: order.maintenanceRequestId, "Assigned to": order.assignedTo,
                "Organization unit": order.organizationUnitId, Scheduled: formatDateTime(order.scheduledAt),
                Notes: order.notes, Site: order.siteLatitude != null ? `${order.siteLatitude}, ${order.siteLongitude}` : null,
              }).map(([label, value]) => (
                <div key={label}><dt className="text-slate-500">{label}</dt><dd>{value ?? "—"}</dd></div>
              ))}
            </dl>
            {manage && !isFallback && (
              <FieldReviewPanel tenantId={tenantId} workOrderId={id} canProcessMeter={[
                Permission.deviceInstall, Permission.deviceUpdate, Permission.inventoryMovementManage,
                Permission.inventorySerialManage, Permission.telemetryManualSubmit,
              ].every(can)} />
            )}
            {manage && <WorkOrderActions tenantId={tenantId} order={order} sync={can(Permission.gisAssetManage)} />}
            <section className="panel space-y-4">
              <h2 className="font-semibold">Status history</h2>
              {history.error ? <ErrorAlert message={history.error.message} onRetry={() => void history.refetch()} />
                : history.isPending ? <LoadingState /> : (
                  <AuditTimeline events={history.data.map((event) => ({
                    id: event.id, timestamp: event.changedAt, actor: event.changedBy, detail: event.notes,
                    title: event.fromStatus ? `${event.fromStatus} →` : "Created", status: event.toStatus,
                  }))} />
                )}
            </section>
            <FieldEvidence tenantId={tenantId} id={id} assignedTo={order.assignedTo} manage={manage}
              upload={can(Permission.fileUpload)}
              issue={can(Permission.inventoryItemRead) && can(Permission.inventoryMaterialRead) && can(Permission.inventoryMovementManage)} />
          </>
        )}
    </div>
  );
}

const statusSchema = z.object({
  status: z.enum(["SCHEDULED", "ASSIGNED", "IN_PROGRESS", "COMPLETED", "CANCELLED"]),
  statusNotes: z.string().trim().max(2000),
});
const assignmentSchema = z.object({ technician: z.string().min(1), assignmentNotes: z.string().trim().max(2000) });
const siteSchema = z.object({ latitude: z.number().min(-90).max(90), longitude: z.number().min(-180).max(180) });

function WorkOrderActions({ tenantId, order, sync }: { tenantId: string; order: WorkOrder; sync: boolean }) {
  const client = useQueryClient();
  const { id, organizationUnitId } = order;
  const active = !["COMPLETED", "CANCELLED"].includes(order.status);
  const technicians = useQuery({
    queryKey: ["maintenance", tenantId, "technicians", organizationUnitId],
    queryFn: () => listAssignableTechnicians(tenantId, organizationUnitId!),
    enabled: Boolean(organizationUnitId) && active,
  });
  const save = useMutation({
    mutationFn: async (operation: () => Promise<unknown>) => { await operation(); },
    onSuccess: async () => {
      await Promise.all([
        client.invalidateQueries({ queryKey: ["maintenance", tenantId] }),
        client.invalidateQueries({ queryKey: ["gis", tenantId] }),
      ]);
    },
  });
  return (
    <section className="panel space-y-5">
      <ErrorAlert message={save.error?.message} />
      <SuccessBanner message={save.isSuccess ? "Work order action completed." : null} />
      {active && (
        <>
          {organizationUnitId && (
            <>
              <h2 className="font-semibold">Assign technician</h2>
              {technicians.error ? <ErrorAlert message={technicians.error.message} onRetry={() => void technicians.refetch()} />
                : technicians.isPending ? <LoadingState /> : (
                  <DynamicForm key={order.assignedTo} schema={assignmentSchema} busy={save.isPending} submitLabel="Assign"
                    onSubmit={({ technician, assignmentNotes }) =>
                      save.mutate(() => assignWorkOrderTechnician(tenantId, id, technician, assignmentNotes))}
                    fields={[
                      { name: "technician", label: "Technician", type: "searchable-select", placeholder: "Choose technician",
                        options: technicians.data.map((t) => ({
                          value: t.userId, label: `${t.fullName ?? t.email ?? t.userId} · ${t.openWorkOrderCount} open`,
                        })) },
                      { name: "assignmentNotes", label: "Assignment notes (optional)", type: "text" },
                    ]} />
                )}
            </>
          )}
          <h2 className="font-semibold">Update status</h2>
          <DynamicForm key={order.status} schema={statusSchema} busy={save.isPending} submitLabel="Save status"
            onSubmit={({ status, statusNotes }) => save.mutate(() => updateWorkOrderStatus(tenantId, id, status, statusNotes))}
            fields={[
              { name: "status", type: "select", label: "Status", options: statusSchema.shape.status.options
                .filter((value) => value !== order.status).map((value) => ({ value, label: value.replace("_", " ") })) },
              { name: "statusNotes", type: "text", label: "Status notes (optional)" },
            ]} />
        </>
      )}
      <h2 className="font-semibold">Site location</h2>
      <DynamicForm<z.infer<typeof siteSchema>> key={`${order.siteLatitude},${order.siteLongitude}`} schema={siteSchema} busy={save.isPending}
        defaultValues={{ latitude: order.siteLatitude ?? undefined, longitude: order.siteLongitude ?? undefined }}
        onSubmit={(coords) => save.mutate(() => updateWorkOrderSiteLocation(tenantId, id, { ...coords, locationSource: "FIELD_SURVEY" }))}
        submitLabel="Save location" fields={[
          { name: "latitude", type: "number", label: "Latitude", step: "any", min: -90, max: 90 },
          { name: "longitude", type: "number", label: "Longitude", step: "any", min: -180, max: 180 },
        ]} />
      {sync && (
        <button className="control" disabled={save.isPending || order.siteLatitude == null || order.siteLongitude == null}
          onClick={() => save.mutate(() => syncWorkOrderToMap(tenantId, id))}>Sync to map</button>
      )}
    </section>
  );
}
