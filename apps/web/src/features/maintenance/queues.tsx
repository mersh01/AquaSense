import { ConfirmationDialog, DataTable, DetailDrawer, DynamicForm, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  createWorkOrder, listMaintenanceRequests, listWorkOrders, updateMaintenanceRequestStatus, type MaintenanceRequest,
} from "@/lib/api/maintenance";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";
import { issueTypeLabel, requestTargetLabel, REQUEST_STATUSES, statusLabel } from "./issue-types";
import { NewVisit } from "./new-visit";

const orderSchema = z.object({ notes: z.string().trim().max(4000), scheduledAt: z.string() });

export function Requests({ tenantId, create, dispatch, manage }: {
  tenantId: string; create: boolean; dispatch: boolean; manage: boolean;
}) {
  const [page, setPage] = useState(0);
  const [request, setRequest] = useState<MaintenanceRequest | null>(null);
  const [pendingStatus, setPendingStatus] = useState<{ request: MaintenanceRequest; next: string } | null>(null);
  const client = useQueryClient();
  const requests = useQuery({
    queryKey: ["maintenance", tenantId, "requests", page], queryFn: () => listMaintenanceRequests(tenantId, page),
  });
  const status = useMutation({
    mutationFn: ({ id, next }: { id: string; next: string }) => updateMaintenanceRequestStatus(tenantId, id, next),
    onSuccess: () => {
      setPendingStatus(null);
      return client.invalidateQueries({ queryKey: ["maintenance", tenantId, "requests"] });
    },
  });
  const order = useMutation({
    mutationFn: ({ notes, scheduledAt }: z.infer<typeof orderSchema>) => createWorkOrder(tenantId, {
      maintenanceRequestId: request!.id, notes: notes || undefined,
      scheduledAt: scheduledAt ? new Date(scheduledAt).toISOString() : undefined,
    }),
    onSuccess: () => {
      setRequest(null);
      return client.invalidateQueries({ queryKey: ["maintenance", tenantId] });
    },
  });
  const total = requests.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">Requests</h2>
        {create && <NewVisit tenantId={tenantId} kind="request" />}
      </div>
      <SuccessBanner message={order.isSuccess ? `Work order ${order.data.number ?? "created"}.` : status.isSuccess ? "Request status updated." : null} />
      <ErrorAlert message={status.error?.message} />
      {requests.error ? <ErrorAlert message={requests.error.message} onRetry={() => void requests.refetch()} /> : (
        <DataTable data={requests.data?.content ?? []} loading={requests.isPending}
          searchPlaceholder="Filter this page of requests" emptyMessage="No matching requests."
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "issueType", header: "Issue", cell: ({ row }) => (
              <div className="min-w-48 max-w-sm break-words">
                <strong>{issueTypeLabel(row.original.issueType)}</strong>
                <p className="text-xs">{row.original.description}</p>
              </div>
            ) },
            { accessorKey: "priority", header: "Priority", cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { header: "Connection or device", accessorFn: (r) => requestTargetLabel(r) },
            { accessorKey: "createdAt", header: "Created", cell: ({ row }) => formatDateTime(row.original.createdAt) },
            { id: "order", header: "", cell: ({ row }) => (
              <div className="flex flex-wrap gap-2">
                {manage && !["CANCELLED", "RESOLVED"].includes(row.original.status) && (
                  <select className="control" aria-label={`Status for ${issueTypeLabel(row.original.issueType)}`} value={row.original.status}
                    disabled={status.isPending}
                    onChange={(event) => {
                      const next = event.target.value;
                      if (next === row.original.status) return;
                      if (next === "CANCELLED" || next === "RESOLVED") {
                        setPendingStatus({ request: row.original, next });
                        return;
                      }
                      status.mutate({ id: row.original.id, next });
                    }}>
                    {REQUEST_STATUSES.map((entry) => (
                      <option key={entry.value} value={entry.value}>{entry.label}</option>
                    ))}
                  </select>
                )}
                {dispatch && !["CANCELLED", "RESOLVED"].includes(row.original.status) && (
                  <button className="control" disabled={order.isPending} onClick={() => { order.reset(); setRequest(row.original); }}>
                    Create work order
                  </button>
                )}
              </div>
            ) },
          ]} />
      )}
      {dispatch && request && (
        <DetailDrawer open title="Create work order" subtitle={issueTypeLabel(request.issueType)}
          onClose={() => { if (!order.isPending) setRequest(null); }}>
          <DynamicForm schema={orderSchema} columns={1} busy={order.isPending} error={order.error?.message}
            submitLabel="Create work order" onSubmit={(v) => order.mutate(v)} fields={[
              { name: "scheduledAt", type: "datetime", label: "Scheduled time (optional, local)" },
              { name: "notes", type: "textarea", label: "Notes (optional)" },
            ]} />
        </DetailDrawer>
      )}
      <ConfirmationDialog
        open={Boolean(pendingStatus)}
        title={pendingStatus?.next === "CANCELLED" ? "Cancel request?" : "Resolve request?"}
        description={pendingStatus ? issueTypeLabel(pendingStatus.request.issueType) : ""}
        confirmLabel={pendingStatus?.next === "CANCELLED" ? "Cancel request" : "Resolve"}
        destructive={pendingStatus?.next === "CANCELLED"}
        busy={status.isPending}
        error={status.error?.message}
        onCancel={() => { status.reset(); setPendingStatus(null); }}
        onConfirm={() => {
          if (pendingStatus) status.mutate({ id: pendingStatus.request.id, next: pendingStatus.next });
        }}
      />
    </section>
  );
}

export function WorkOrders({ tenantId }: { tenantId: string }) {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const orders = useQuery({
    queryKey: ["maintenance", tenantId, "orders", page, search],
    queryFn: () => listWorkOrders(tenantId, page, 20, search),
  });
  const total = orders.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">Work orders</h2>
        <input className="control" type="search" value={search} aria-label="Search work orders" placeholder="Search work orders"
          onChange={(event) => { setPage(0); setSearch(event.target.value); }} />
      </div>
      {orders.error ? <ErrorAlert message={orders.error.message} onRetry={() => void orders.refetch()} /> : (
        <DataTable data={orders.data?.content ?? []} loading={orders.isPending}
          searchable={false} emptyMessage="No matching work orders."
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "number", header: "Work order", cell: ({ row }) => (
              <Link className="font-medium text-sky-800 underline" href={`/admin/maintenance/work-orders/${row.original.id}`}>
                {row.original.number ?? "Work order"}
              </Link>
            ) },
            { accessorKey: "issueType", header: "Issue", cell: ({ row }) => issueTypeLabel(row.original.issueType) },
            { header: "Connection or device", accessorFn: (row) => row.connectionNumber || row.deviceSerial || row.connectionAddress || "—" },
            { accessorKey: "status", header: "Status", cell: ({ row }) => statusLabel(row.original.status) },
            { accessorKey: "assignedToName", header: "Assigned", cell: ({ row }) => row.original.assignedToName ?? "Unassigned" },
            { accessorKey: "scheduledAt", header: "Scheduled", cell: ({ row }) => formatDateTime(row.original.scheduledAt) },
            { accessorKey: "notes", header: "Notes" },
          ]} />
      )}
    </section>
  );
}
