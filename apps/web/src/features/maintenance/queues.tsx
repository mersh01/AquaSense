import { DataTable, DetailDrawer, DynamicForm, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import { createWorkOrder, listMaintenanceRequests, listWorkOrders, type MaintenanceRequest } from "@/lib/api/maintenance";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";
import { NewVisit } from "./new-visit";

const orderSchema = z.object({ notes: z.string().trim().max(4000), scheduledAt: z.string() });

export function Requests({ tenantId, create, dispatch }: {
  tenantId: string; create: boolean; dispatch: boolean;
}) {
  const [page, setPage] = useState(0);
  const [request, setRequest] = useState<MaintenanceRequest | null>(null);
  const client = useQueryClient();
  const requests = useQuery({
    queryKey: ["maintenance", tenantId, "requests", page], queryFn: () => listMaintenanceRequests(tenantId, page),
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
      <h2 className="font-semibold">Requests</h2>
      {create && <NewVisit tenantId={tenantId} kind="request" />}
      <SuccessBanner message={order.isSuccess ? `Work order ${order.data.id} created.` : null} />
      {requests.error ? <ErrorAlert message={requests.error.message} onRetry={() => void requests.refetch()} /> : (
        <DataTable data={requests.data?.content ?? []} loading={requests.isPending}
          searchPlaceholder="Filter this page of requests" emptyMessage="No matching requests."
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "issueType", header: "Issue", cell: ({ row }) => (
              <div className="min-w-48 max-w-sm break-words">
                <strong>{row.original.issueType}</strong>
                <p className="text-xs">{row.original.description}</p>
              </div>
            ) },
            { accessorKey: "priority", header: "Priority", cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { header: "Connection or device", accessorFn: (r) => r.serviceConnectionId ?? r.deviceId ?? "—" },
            { accessorKey: "createdAt", header: "Created", cell: ({ row }) => formatDateTime(row.original.createdAt) },
            { id: "order", header: "", cell: ({ row }) => dispatch && !["CANCELLED", "RESOLVED"].includes(row.original.status) && (
              <button className="control" disabled={order.isPending} onClick={() => { order.reset(); setRequest(row.original); }}>
                Create work order
              </button>
            ) },
          ]} />
      )}
      {dispatch && request && (
        <DetailDrawer open title="Create work order" subtitle={`${request.issueType} · ${request.id}`}
          onClose={() => { if (!order.isPending) setRequest(null); }}>
          <DynamicForm schema={orderSchema} columns={1} busy={order.isPending} error={order.error?.message}
            submitLabel="Create work order" onSubmit={(v) => order.mutate(v)} fields={[
              { name: "scheduledAt", type: "datetime", label: "Scheduled time (optional, local)" },
              { name: "notes", type: "textarea", label: "Notes (optional)" },
            ]} />
        </DetailDrawer>
      )}
    </section>
  );
}

export function WorkOrders({ tenantId }: { tenantId: string }) {
  const [page, setPage] = useState(0);
  const orders = useQuery({
    queryKey: ["maintenance", tenantId, "orders", page], queryFn: () => listWorkOrders(tenantId, page),
  });
  const total = orders.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Work orders</h2>
      {orders.error ? <ErrorAlert message={orders.error.message} onRetry={() => void orders.refetch()} /> : (
        <DataTable data={orders.data?.content ?? []} loading={orders.isPending}
          searchPlaceholder="Filter this page of orders" emptyMessage="No matching work orders."
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "id", header: "Work order", cell: ({ row }) => (
              <Link className="font-medium text-sky-800 underline" href={`/admin/maintenance/work-orders/${row.original.id}`}>
                {row.original.id.slice(0, 8)}…
              </Link>
            ) },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { accessorKey: "assignedTo", header: "Assigned", cell: ({ row }) => row.original.assignedTo ?? "Unassigned" },
            { accessorKey: "scheduledAt", header: "Scheduled", cell: ({ row }) => formatDateTime(row.original.scheduledAt) },
            { accessorKey: "notes", header: "Notes" },
          ]} />
      )}
    </section>
  );
}
