"use client";

import { DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import { listSupportSlaOverdue, listSupportTickets, type SupportTicket } from "@/lib/api/support";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useLocaleFormatters } from "@/i18n/format";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { useTranslations } from "next-intl";
import Link from "next/link";
import { useState } from "react";
import { categoryLabel } from "./categories";
import { NewTicket } from "./new-ticket";

export function TicketQueues({ tenantId }: { tenantId: string }) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
  const columns: ColumnDef<SupportTicket>[] = [
    { accessorKey: "ticketNumber", header: t("support.ticket"), cell: ({ row }) => (
      <Link className="font-medium text-sky-800 underline" href={`/admin/support/${row.original.id}`}>
        {row.original.ticketNumber}
      </Link>
    ) },
    { accessorKey: "subject", header: t("support.subject") },
    { accessorKey: "category", header: t("common.category"), cell: ({ row }) => categoryLabel(row.original.category, t) },
    { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
    { accessorKey: "priority", header: t("common.priority"), cell: ({ row }) => <StatusBadge status={row.original.priority} /> },
    { accessorKey: "slaResolutionDueAt", header: t("support.resolutionDue"), cell: ({ row }) => formatDateTime(row.original.slaResolutionDueAt) },
  ];
  return (
    <>
      <SuccessBanner message={created} />
      <section className="panel space-y-3">
        <h2 className="font-semibold">{t("support.slaOverdue")} <StatusBadge status={overdue.data?.length.toString()} tone="amber" /></h2>
        {overdue.error ? <ErrorAlert message={overdue.error.message} onRetry={() => void overdue.refetch()} /> : (
          <DataTable data={overdue.data ?? []} loading={overdue.isPending} columns={columns}
            searchPlaceholder={t("support.filterOverdue")} emptyMessage={t("support.noOverdueTickets")} />
        )}
      </section>
      <section className="panel space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="font-semibold">{t("support.tickets")}</h2>
          <div className="flex flex-wrap gap-2">
            <select aria-label={t("common.filterByStatus")} className="control" value={status}
              onChange={(event) => { setStatus(event.target.value); setPage(0); }}>
              <option value="">{t("common.allStatuses")}</option>
              <option value="OPEN">{t("support.statusOpen")}</option>
              <option value="IN_PROGRESS">{t("support.statusInProgress")}</option>
              <option value="RESOLVED">{t("support.statusResolved")}</option>
              <option value="CLOSED">{t("support.statusClosed")}</option>
            </select>
            {can(Permission.supportTicketCreate) && (
              <button className="control" onClick={() => { setCreated(""); setCreating(true); }}>{t("support.newTicket")}</button>
            )}
          </div>
        </div>
        {tickets.error ? <ErrorAlert message={tickets.error.message} onRetry={() => void tickets.refetch()} /> : (
          <DataTable data={tickets.data?.content ?? []} loading={tickets.isPending} columns={columns}
            searchable={false} emptyMessage={t("support.noTickets")} pageSize={20}
            serverPage={{ index: page, count: tickets.data?.totalPages ?? 0, total: tickets.data?.totalElements ?? 0, onChange: setPage }} />
        )}
      </section>
      {creating && can(Permission.supportTicketCreate) && (
        <NewTicket tenantId={tenantId} onClose={() => setCreating(false)} onCreated={(ticket) => {
          setCreating(false);
          setStatus("");
          setPage(0);
          setCreated(t("support.ticketCreated", { number: ticket.ticketNumber }));
        }} />
      )}
    </>
  );
}
