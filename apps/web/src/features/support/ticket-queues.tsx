import { DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import { listSupportSlaOverdue, listSupportTickets, type SupportTicket } from "@/lib/api/support";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import Link from "next/link";
import { useState } from "react";
import { categoryLabel } from "./categories";
import { NewTicket } from "./new-ticket";

const columns: ColumnDef<SupportTicket>[] = [
  { accessorKey: "ticketNumber", header: "Ticket", cell: ({ row }) => (
    <Link className="font-medium text-sky-800 underline" href={`/admin/support/${row.original.id}`}>
      {row.original.ticketNumber}
    </Link>
  ) },
  { accessorKey: "subject", header: "Subject" },
  { accessorKey: "category", header: "Category", cell: ({ row }) => categoryLabel(row.original.category) },
  { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
  { accessorKey: "priority", header: "Priority", cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
  { accessorKey: "slaResolutionDueAt", header: "Resolution due", cell: ({ row }) => formatDateTime(row.original.slaResolutionDueAt) },
];

export function TicketQueues({ tenantId }: { tenantId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState("");
  const [creating, setCreating] = useState(false);
  const [created, setCreated] = useState("");
  const tickets = useQuery({
    queryKey: ["support", tenantId, "tickets", page, status],
    queryFn: () => listSupportTickets(tenantId, page, 20, status),
  });
  const overdue = useQuery({
    queryKey: ["support", tenantId, "overdue"],
    queryFn: () => listSupportSlaOverdue(tenantId),
  });
  return (
    <>
      <SuccessBanner message={created} />
      <section className="panel space-y-3">
        <h2 className="font-semibold">SLA overdue <StatusBadge status={overdue.data?.length.toString()} tone="amber" /></h2>
        {overdue.error ? <ErrorAlert message={overdue.error.message} onRetry={() => void overdue.refetch()} /> : (
          <DataTable data={overdue.data ?? []} loading={overdue.isPending} columns={columns}
            searchPlaceholder="Filter overdue tickets" emptyMessage="No overdue tickets found." />
        )}
      </section>
      <section className="panel space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="font-semibold">Tickets</h2>
          <div className="flex flex-wrap gap-2">
            <select aria-label="Filter by status" className="control" value={status}
              onChange={(event) => { setStatus(event.target.value); setPage(0); }}>
              <option value="">All statuses</option>
              <option value="OPEN">Open</option>
              <option value="IN_PROGRESS">In progress</option>
              <option value="RESOLVED">Resolved</option>
              <option value="CLOSED">Closed</option>
            </select>
            {can(Permission.supportTicketCreate) && (
              <button className="control" onClick={() => { setCreated(""); setCreating(true); }}>New ticket</button>
            )}
          </div>
        </div>
        {tickets.error ? <ErrorAlert message={tickets.error.message} onRetry={() => void tickets.refetch()} /> : (
          <DataTable data={tickets.data?.content ?? []} loading={tickets.isPending} columns={columns}
            searchable={false} emptyMessage="No tickets found." pageSize={20}
            serverPage={{ index: page, count: tickets.data?.totalPages ?? 0, total: tickets.data?.totalElements ?? 0, onChange: setPage }} />
        )}
      </section>
      {creating && can(Permission.supportTicketCreate) && (
        <NewTicket tenantId={tenantId} onClose={() => setCreating(false)} onCreated={(ticket) => {
          setCreating(false);
          setStatus("");
          setPage(0);
          setCreated(`Ticket ${ticket.ticketNumber} created.`);
        }} />
      )}
    </>
  );
}
