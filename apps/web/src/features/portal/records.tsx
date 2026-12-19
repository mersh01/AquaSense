import { AuditTimeline, DataTable, StatusBadge, type TimelineEvent } from "@/components/shared";
import {
  getPortalInvoice, getPortalServiceRequest, getPortalSupportTicket,
  listPortalInvoices, listPortalServiceRequests, listPortalSupportTickets,
  type PortalConnection, type PortalInvoiceDetail, type PortalServiceRequest, type PortalSupportTicket,
} from "@/lib/api/portal";
import { formatDateTime } from "@/lib/utils";
import { PortalRecords } from "./portal-records";
import { NewRequest, NewTicket } from "./submissions";

export function Invoices({ tenantId }: { tenantId: string }) {
  return (
    <PortalRecords
      tenantId={tenantId}
      resource="invoices"
      title="Issued invoices"
      emptyMessage="No issued invoices yet."
      list={listPortalInvoices}
      get={getPortalInvoice}
      columns={[
        { accessorKey: "invoiceNumber", header: "Invoice" },
        { accessorKey: "issueDate", header: "Issued" },
        { accessorKey: "dueDate", header: "Due" },
        { header: "Total", cell: ({ row }) => `${row.original.totalAmount} ${row.original.currencyCode}` },
        { header: "Balance due", cell: ({ row }) => `${row.original.balanceDue} ${row.original.currencyCode}` },
        { header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
      ]}
      detailTitle={(row) => `invoice ${row.invoiceNumber}`}
      renderDetail={(invoice) => <InvoiceDetail invoice={invoice} />}
    />
  );
}

function InvoiceDetail({ invoice }: { invoice: PortalInvoiceDetail }) {
  return (
    <div className="space-y-4 text-sm">
      <StatusBadge status={invoice.status} />
      <p>Issued {invoice.issueDate} · Due {invoice.dueDate}</p>
      <p>Tariff: {invoice.tariffName} ({invoice.tariffCode})</p>
      <p>Consumption: {invoice.billableConsumption} {invoice.consumptionUnit}</p>
      <DataTable
        data={invoice.items}
        columns={[
          { accessorKey: "description", header: "Description" },
          { accessorKey: "quantity", header: "Qty" },
          { accessorKey: "unitPrice", header: "Unit price" },
          { accessorKey: "amount", header: "Amount" },
        ]}
        searchable={false}
        emptyMessage="No invoice items."
      />
      <dl className="space-y-2 tabular-nums">
        {[
          ["Subtotal", invoice.subtotal], ["Tax", invoice.taxAmount], ["Total", invoice.totalAmount],
          ["Paid", invoice.paidAmount], ["Balance due", invoice.balanceDue],
        ].map(([label, amount]) => (
          <div key={label} className="flex justify-between gap-2 last:font-semibold">
            <dt>{label}</dt><dd>{amount} {invoice.currencyCode}</dd>
          </div>
        ))}
      </dl>
    </div>
  );
}

type HistoryProps = { tenantId: string; readable: boolean; connection?: PortalConnection };

export function ServiceRequests({ tenantId, readable, connection }: HistoryProps) {
  return (
    <PortalRecords
      tenantId={tenantId}
      resource="requests"
      title="Service requests"
      emptyMessage="No service requests submitted yet."
      readable={readable}
      create={connection && ((onCreated) => (
        <NewRequest key={connection.id} tenantId={tenantId} connection={connection} onCreated={onCreated} />
      ))}
      list={listPortalServiceRequests}
      get={getPortalServiceRequest}
      columns={[
        { header: "Issue", cell: ({ row }) => row.original.issueType.replaceAll("_", " ") },
        { header: "Priority", cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
        { header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        { header: "Work order", cell: ({ row }) => <StatusBadge status={row.original.workOrderStatus ?? "PENDING_DISPATCH"} /> },
        { header: "Description", cell: ({ row }) => <p className="line-clamp-2 break-words">{row.original.description}</p> },
      ]}
      detailTitle={(row) => `request · ${row.issueType.replaceAll("_", " ")} · ${formatDateTime(row.createdAt)}`}
      renderDetail={(request) => <RequestDetail request={request} />}
    />
  );
}

function RequestDetail({ request }: { request: PortalServiceRequest }) {
  const events: TimelineEvent[] = [{ id: "submitted", timestamp: request.createdAt, title: "Request submitted" }];
  if (request.workOrderScheduledAt) {
    events.push({ id: "scheduled", timestamp: request.workOrderScheduledAt, title: "Work scheduled for" });
  }
  if (request.workOrderCompletedAt) {
    events.push({ id: "completed", timestamp: request.workOrderCompletedAt, title: "Work completed" });
  }
  return (
    <div className="space-y-4 break-words text-sm">
      <p>Request: <StatusBadge status={request.status} /> · Priority: <StatusBadge status={request.priority} /></p>
      <p className="whitespace-pre-wrap">{request.description}</p>
      <p>Work order: <StatusBadge status={request.workOrderStatus ?? "PENDING_DISPATCH"} /></p>
      <AuditTimeline events={events} />
      <p className="text-xs text-slate-600">Request last updated: {formatDateTime(request.updatedAt)}</p>
    </div>
  );
}

export function SupportTickets({ tenantId, readable, connection }: HistoryProps) {
  return (
    <PortalRecords
      tenantId={tenantId}
      resource="tickets"
      title="Support tickets"
      emptyMessage="No support tickets yet."
      readable={readable}
      create={connection && ((onCreated) => (
        <NewTicket key={connection.id} tenantId={tenantId} connection={connection} onCreated={onCreated} />
      ))}
      list={listPortalSupportTickets}
      get={getPortalSupportTicket}
      columns={[
        { accessorKey: "ticketNumber", header: "Ticket" },
        { accessorKey: "category", header: "Category" },
        { header: "Priority", cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
        { header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        { accessorKey: "subject", header: "Subject" },
      ]}
      detailTitle={(row) => `ticket ${row.ticketNumber}`}
      renderDetail={(ticket) => <TicketDetail ticket={ticket} />}
    />
  );
}

function TicketDetail({ ticket }: { ticket: PortalSupportTicket }) {
  return (
    <div className="space-y-4 break-words text-sm">
      <h3 className="font-semibold">{ticket.subject}</h3>
      <p>Status: <StatusBadge status={ticket.status} /> · Priority: <StatusBadge status={ticket.priority} /></p>
      <p className="whitespace-pre-wrap">{ticket.description}</p>
      <p>Opened: {formatDateTime(ticket.createdAt)}</p>
      {ticket.slaResponseDueAt && <p>Response due: {formatDateTime(ticket.slaResponseDueAt)}</p>}
      {ticket.firstRespondedAt && <p>First response: {formatDateTime(ticket.firstRespondedAt)}</p>}
      {ticket.slaResolutionDueAt && <p>Resolution due: {formatDateTime(ticket.slaResolutionDueAt)}</p>}
      {ticket.resolvedAt && <p>Resolved: {formatDateTime(ticket.resolvedAt)}</p>}
      {ticket.closedAt && <p>Closed: {formatDateTime(ticket.closedAt)}</p>}
    </div>
  );
}
