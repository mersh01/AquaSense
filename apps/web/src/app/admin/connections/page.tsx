"use client";

import { ConfirmationDialog, DataTable, ErrorAlert, PageHeader, StatusBadge, SuccessBanner } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { ConnectionRegistration } from "@/features/connections/registration";
import { PendingChanges, StatusHistory } from "@/features/connections/status";
import { listConnections, updateConnectionStatus, type ServiceConnection } from "@/lib/api/connections";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";

export default function ConnectionsAdminPage() {
  const { can } = useTenantPermissions(useActiveTenantId());
  return (
    <div className="space-y-6">
      <PageHeader title="Service connections" description="Manage service status, customer assignments and site locations." />
      <TenantAccess permission={Permission.connectionRead}>
        {(tenantId) => <Connections tenantId={tenantId} can={can} />}
      </TenantAccess>
    </div>
  );
}

function Connections({ tenantId, can }: { tenantId: string; can: (code: string) => boolean }) {
  const client = useQueryClient();
  const canUpdate = can(Permission.connectionUpdate);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [history, setHistory] = useState<ServiceConnection | null>(null);
  const [pending, setPending] = useState<ServiceConnection | null>(null);
  const list = useQuery({
    queryKey: ["connections", tenantId, "directory", page, status],
    queryFn: () => listConnections(tenantId, page, 20, { status }),
  });
  const change = useMutation({
    mutationFn: (item: ServiceConnection) => item.status === "ACTIVE"
      ? updateConnectionStatus(tenantId, item.id, "SUSPENDED", "Suspended from admin")
      : updateConnectionStatus(tenantId, item.id, "ACTIVE", "Reconnected"),
    onSuccess: () => {
      setPending(null);
      return client.invalidateQueries({ queryKey: ["connections", tenantId] });
    },
  });
  const action = pending?.status === "ACTIVE" ? "Suspend" : "Reconnect";
  return (
    <>
      {can(Permission.connectionStatusApprove) && <PendingChanges tenantId={tenantId} />}
      <SuccessBanner message={change.data && (change.data.pendingStatusChangeRequest
        ? `Status change to ${change.data.pendingStatusChangeRequest.toStatus} submitted for approval.`
        : `Connection status updated to ${change.data.connection.status}.`)} />
      <ErrorAlert message={list.error?.message} onRetry={() => void list.refetch()} />
      <label className="block text-sm">Filter by status
        <select className="ml-2 rounded-md border px-3 py-2" value={status} onChange={(event) => {
          setPage(0); setStatus(event.target.value); setHistory(null);
        }}>
          <option value="">All statuses</option>
          {["PENDING", "ACTIVE", "SUSPENDED", "DISCONNECTED", "CLOSED"].map((value) => <option key={value}>{value}</option>)}
        </select>
      </label>
      {!list.isError && <DataTable<ServiceConnection> data={list.data?.content ?? []}
        loading={list.isLoading} searchable={false} emptyMessage="No matching service connections." pageSize={20}
        serverPage={{ index: page, count: list.data?.totalPages ?? 0, total: list.data?.totalElements ?? 0, onChange: (index) => {
          setPage(index); setHistory(null);
        } }}
        columns={[
          { accessorKey: "connectionNumber", header: "Number", cell: ({ row }) => (
            <Link className="text-sky-800 hover:underline" href={`/admin/connections/${row.original.id}`}>{row.original.connectionNumber}</Link>
          ) },
          { accessorKey: "serviceType", header: "Type" },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          { id: "location", header: "Location", cell: ({ row: { original: item } }) =>
            item.serviceLatitude != null && item.serviceLongitude != null
              ? `${item.serviceLatitude.toFixed(5)}, ${item.serviceLongitude.toFixed(5)}`
              : canUpdate ? <Link className="text-sky-800 hover:underline" href={`/admin/connections/${item.id}`}>Add location</Link> : "—" },
          { id: "actions", header: "Actions", cell: ({ row: { original: item } }) => (
            <div className="flex gap-3">
              <button type="button" className="text-sky-800 hover:underline" onClick={() => setHistory(item)}>History</button>
              {canUpdate && ["ACTIVE", "SUSPENDED"].includes(item.status) && (
                <button type="button" className="text-amber-800 hover:underline" disabled={change.isPending}
                  onClick={() => { change.reset(); setPending(item); }}>{item.status === "ACTIVE" ? "Suspend" : "Reconnect"}</button>
              )}
            </div>
          ) },
        ]} />}
      {history && <div>
        <Link className="text-sm text-sky-800 hover:underline" href={`/admin/connections/${history.id}`}>{history.connectionNumber}</Link>
        <StatusHistory tenantId={tenantId} connectionId={history.id} />
      </div>}
      {pending && canUpdate && <ConfirmationDialog open title={`${action} connection?`} confirmLabel={action}
        description={`${action} ${pending.connectionNumber}? The change may require approval.`}
        destructive={pending.status === "ACTIVE"} error={change.error?.message} busy={change.isPending}
        onCancel={() => setPending(null)} onConfirm={() => change.mutate(pending)} />}
      {can(Permission.connectionCreate) && <ConnectionRegistration tenantId={tenantId}
        readCustomers={can(Permission.customerRead)} readUnits={can(Permission.organizationRead)} />}
    </>
  );
}
