"use client";

import {
  AuditTimeline, DetailDrawer, DynamicForm, ErrorAlert, LoadingState, PageHeader, StatusBadge,
} from "@/components/shared";
import { SupportSlaPanel } from "@/components/support/support-sla-panel";
import {
  assignSupportTicket, escalateSupportTicketPriority, getSupportTicket, listSupportTicketStatusHistory,
  updateSupportTicketStatus, type SupportTicket,
} from "@/lib/api/support";
import { listTenantMembers } from "@/lib/api/roles";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { z } from "zod";
import { categoryLabel, priorityLabel, ticketStatusLabel } from "./categories";
import { TicketConversation } from "./ticket-conversation";
import { TicketLinks } from "./ticket-links";

type Translate = (key: string, values?: Record<string, string | number>) => string;

export function TicketDetail({ tenantId, ticketId }: { tenantId: string; ticketId: string }) {
  const t = useTranslations();
  const { can } = useTenantPermissions(tenantId);
  const ticket = useQuery({
    queryKey: ["support", tenantId, ticketId],
    queryFn: () => getSupportTicket(tenantId, ticketId),
  });
  const history = useQuery({
    queryKey: ["support", tenantId, ticketId, "history"],
    queryFn: () => listSupportTicketStatusHistory(tenantId, ticketId),
    enabled: ticket.isSuccess,
  });
  const manage = can(Permission.supportTicketManage);
  const data = ticket.data;
  const [manageOpen, setManageOpen] = useState(false);
  const [assignOpen, setAssignOpen] = useState(false);
  return (
    <div className="space-y-6 break-words">
      <PageHeader backHref="/admin/support" backLabel={t("support.backToSupport")}
        title={data ? `${data.ticketNumber} — ${data.subject}` : t("support.supportTicket")}
        badge={data && <StatusBadge status={ticketStatusLabel(data.status, t)} />}
        actions={manage && data && data.status !== "CLOSED" ? (
          <div className="flex flex-wrap gap-2">
            <button className="control" type="button" onClick={() => setManageOpen(true)}>{t("support.updateTicket")}</button>
            <button className="control" type="button" onClick={() => setAssignOpen(true)}>{t("support.assign")}</button>
          </div>
        ) : undefined} />
      {ticket.error ? <ErrorAlert message={ticket.error.message} onRetry={() => void ticket.refetch()} /> : !data ? (
        <LoadingState label={t("support.loadingTicket")} />
      ) : (
        <>
          <p className="text-sm">{categoryLabel(data.category, t)} · {priorityLabel(data.priority, t)} · {t("support.assignedTo", { name: data.assignedToName ?? "—" })}</p>
          {data.description ? <p className="text-sm">{data.description}</p> : null}
          <SupportSlaPanel ticket={data} />
          {manage && data.status !== "CLOSED" && manageOpen && (
            <ManageTicket tenantId={tenantId} ticket={data} onClose={() => setManageOpen(false)} />
          )}
          {manage && data.status !== "CLOSED" && assignOpen && (
            <AssignTicket tenantId={tenantId} ticket={data} onClose={() => setAssignOpen(false)} />
          )}
          <TicketLinks tenantId={tenantId} ticketId={ticketId} manage={manage} />
          <TicketConversation tenantId={tenantId} ticketId={ticketId} status={data.status} manage={manage} />
          <section className="panel space-y-4">
            <h2 className="font-semibold">{t("support.statusHistory")}</h2>
            {history.error ? <ErrorAlert message={history.error.message} onRetry={() => void history.refetch()} />
              : history.isPending ? <LoadingState /> : (
                <AuditTimeline events={history.data.map((row) => ({
                  id: row.id, timestamp: row.changedAt, actor: row.changedBy, detail: row.notes,
                  title: row.fromStatus ? `${ticketStatusLabel(row.fromStatus, t)} →` : t("common.created"),
                  status: ticketStatusLabel(row.toStatus, t),
                }))} />
              )}
          </section>
        </>
      )}
    </div>
  );
}

function changeSchema(t: Translate) {
  return z.object({ action: z.string().min(1, t("support.chooseAction")), notes: z.string().trim() });
}
function assignSchema(t: Translate) {
  return z.object({ assignedTo: z.string().min(1, t("support.chooseStaff")) });
}
const priorities = ["LOW", "NORMAL", "HIGH", "URGENT"];

function ManageTicket({ tenantId, ticket, onClose }: { tenantId: string; ticket: SupportTicket; onClose: () => void }) {
  const t = useTranslations();
  const client = useQueryClient();
  const change = useMutation({
    mutationFn: ({ action, notes }: z.infer<ReturnType<typeof changeSchema>>) => {
      const [kind, value] = action.split(":");
      return kind === "status"
        ? updateSupportTicketStatus(tenantId, ticket.id, value, notes)
        : escalateSupportTicketPriority(tenantId, ticket.id, value, notes);
    },
    onSuccess: () => {
      onClose();
      return client.invalidateQueries({ queryKey: ["support", tenantId] });
    },
  });
  const statuses = ticket.status === "RESOLVED" ? ["IN_PROGRESS", "CLOSED"]
    : ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"].filter((s) => s !== ticket.status);
  const higher = ticket.status === "RESOLVED" ? [] : priorities.slice(priorities.indexOf(ticket.priority) + 1);
  return (
    <DetailDrawer open title={t("support.updateTicket")} onClose={() => { if (!change.isPending) onClose(); }}>
      <ErrorAlert message={change.error?.message} />
      <DynamicForm key={`${ticket.status}:${ticket.priority}`} schema={changeSchema(t)} busy={change.isPending}
        submitLabel={t("support.applyChange")} onSubmit={(values) => change.mutate(values)} fields={[
          { name: "action", type: "select", label: t("support.action"), options: [
            ...statuses.map((s) => ({ value: `status:${s}`, label: t("support.setStatusTo", { status: ticketStatusLabel(s, t) }) })),
            ...higher.map((p) => ({ value: `priority:${p}`, label: t("support.escalatePriorityTo", { priority: priorityLabel(p, t) }) })),
          ] },
          { name: "notes", type: "text", label: t("common.notesOptional") },
        ]} />
    </DetailDrawer>
  );
}

function AssignTicket({ tenantId, ticket, onClose }: { tenantId: string; ticket: SupportTicket; onClose: () => void }) {
  const t = useTranslations();
  const client = useQueryClient();
  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
  });
  const assign = useMutation({
    mutationFn: (assignedTo: string) => assignSupportTicket(tenantId, ticket.id, assignedTo),
    onSuccess: () => {
      onClose();
      return client.invalidateQueries({ queryKey: ["support", tenantId] });
    },
  });
  return (
    <DetailDrawer open title={t("support.assignTicket")} onClose={() => { if (!assign.isPending) onClose(); }}>
      <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
      <ErrorAlert message={assign.error?.message} />
      {members.data?.length ? (
        <DynamicForm key={ticket.assignedTo ?? "unassigned"} schema={assignSchema(t)} busy={assign.isPending}
          submitLabel={t("support.assign")} defaultValues={{ assignedTo: ticket.assignedTo ?? "" }}
          onSubmit={(values) => assign.mutate(values.assignedTo)} fields={[
            { name: "assignedTo", type: "select", label: t("common.staffMember"), colSpan: 2, options: members.data.map((member) => ({
              value: member.id, label: member.fullName || member.email || t("common.staffMember"),
            })) },
          ]} />
      ) : members.isSuccess ? <p className="text-sm text-slate-600">{t("support.noMembersAssign")}</p> : null}
    </DetailDrawer>
  );
}
