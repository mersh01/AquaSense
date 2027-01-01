"use client";

import { ConfirmationDialog, DataTable, DetailDrawer, DynamicForm, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  createWorkOrder, listMaintenanceRequests, listWorkOrders, updateMaintenanceRequestStatus, type MaintenanceRequest,
} from "@/lib/api/maintenance";
import { useLocaleFormatters } from "@/i18n/format";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";
import { issueTypeLabel, requestTargetLabel, REQUEST_STATUSES, statusLabel } from "./issue-types";
import { NewVisit } from "./new-visit";

const orderSchema = z.object({ notes: z.string().trim().max(4000), scheduledAt: z.string() });

export function Requests({ tenantId, create, dispatch, manage }: {
  tenantId: string; create: boolean; dispatch: boolean; manage: boolean;
}) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
        <h2 className="font-semibold">{t("maintenance.requests")}</h2>
        {create && <NewVisit tenantId={tenantId} kind="request" />}
      </div>
      <SuccessBanner message={order.isSuccess ? t("maintenance.workOrderCreated", { number: order.data.number ?? t("maintenance.createdFallback") }) : status.isSuccess ? t("maintenance.requestStatusUpdated") : null} />
      <ErrorAlert message={status.error?.message} />
      {requests.error ? <ErrorAlert message={requests.error.message} onRetry={() => void requests.refetch()} /> : (
        <DataTable data={requests.data?.content ?? []} loading={requests.isPending}
          searchPlaceholder={t("maintenance.filterRequests")} emptyMessage={t("maintenance.noMatchingRequests")}
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "issueType", header: t("maintenance.issue"), cell: ({ row }) => (
              <div className="min-w-48 max-w-sm break-words">
                <strong>{issueTypeLabel(row.original.issueType, t)}</strong>
                <p className="text-xs">{row.original.description}</p>
              </div>
            ) },
            { accessorKey: "priority", header: t("common.priority"), cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { header: t("maintenance.connectionOrDevice"), accessorFn: (r) => requestTargetLabel(r) },
            { accessorKey: "createdAt", header: t("common.created"), cell: ({ row }) => formatDateTime(row.original.createdAt) },
            { id: "order", header: "", cell: ({ row }) => (
              <div className="flex flex-wrap gap-2">
                {manage && !["CANCELLED", "RESOLVED"].includes(row.original.status) && (
                  <select className="control" aria-label={t("maintenance.statusFor", { issue: issueTypeLabel(row.original.issueType, t) })} value={row.original.status}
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
                      <option key={entry.value} value={entry.value}>{t(entry.labelKey)}</option>
                    ))}
                  </select>
                )}
                {dispatch && !["CANCELLED", "RESOLVED"].includes(row.original.status) && (
                  <button className="control" disabled={order.isPending} onClick={() => { order.reset(); setRequest(row.original); }}>
                    {t("maintenance.createWorkOrder")}
                  </button>
                )}
              </div>
            ) },
          ]} />
      )}
      {dispatch && request && (
        <DetailDrawer open title={t("maintenance.createWorkOrder")} subtitle={issueTypeLabel(request.issueType, t)}
          onClose={() => { if (!order.isPending) setRequest(null); }}>
          <DynamicForm schema={orderSchema} columns={1} busy={order.isPending} error={order.error?.message}
            submitLabel={t("maintenance.createWorkOrder")} onSubmit={(v) => order.mutate(v)} fields={[
              { name: "scheduledAt", type: "datetime", label: t("maintenance.scheduledTimeOptional") },
              { name: "notes", type: "textarea", label: t("common.notesOptional") },
            ]} />
        </DetailDrawer>
      )}
      <ConfirmationDialog
        open={Boolean(pendingStatus)}
        title={pendingStatus?.next === "CANCELLED" ? t("maintenance.cancelRequestTitle") : t("maintenance.resolveRequestTitle")}
        description={pendingStatus ? issueTypeLabel(pendingStatus.request.issueType, t) : ""}
        confirmLabel={pendingStatus?.next === "CANCELLED" ? t("maintenance.cancelRequest") : t("maintenance.resolve")}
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
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
        <h2 className="font-semibold">{t("maintenance.workOrders")}</h2>
        <input className="control" type="search" value={search} aria-label={t("maintenance.searchWorkOrders")} placeholder={t("maintenance.searchWorkOrders")}
          onChange={(event) => { setPage(0); setSearch(event.target.value); }} />
      </div>
      {orders.error ? <ErrorAlert message={orders.error.message} onRetry={() => void orders.refetch()} /> : (
        <DataTable data={orders.data?.content ?? []} loading={orders.isPending}
          searchable={false} emptyMessage={t("maintenance.noMatchingWorkOrders")}
          pageSize={20} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }}
          columns={[
            { accessorKey: "number", header: t("maintenance.workOrder"), cell: ({ row }) => (
              <Link className="font-medium text-sky-800 underline" href={`/admin/maintenance/work-orders/${row.original.id}`}>
                {row.original.number ?? t("maintenance.workOrder")}
              </Link>
            ) },
            { accessorKey: "issueType", header: t("maintenance.issue"), cell: ({ row }) => issueTypeLabel(row.original.issueType, t) },
            { header: t("maintenance.connectionOrDevice"), accessorFn: (row) => row.connectionNumber || row.deviceSerial || row.connectionAddress || "—" },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => statusLabel(row.original.status, t) },
            { accessorKey: "assignedToName", header: t("maintenance.assigned"), cell: ({ row }) => row.original.assignedToName ?? t("maintenance.unassigned") },
            { accessorKey: "scheduledAt", header: t("maintenance.scheduled"), cell: ({ row }) => formatDateTime(row.original.scheduledAt) },
            { accessorKey: "notes", header: t("common.notes") },
          ]} />
      )}
    </section>
  );
}
