import {
  AuditTimeline, DynamicForm, ErrorAlert, LoadingState, PageHeader, StatusBadge, SuccessBanner,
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
import { z } from "zod";
import { TicketConversation } from "./ticket-conversation";
import { TicketLinks } from "./ticket-links";

export function TicketDetail({ tenantId, ticketId }: { tenantId: string; ticketId: string }) {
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
  return (
    <div className="space-y-6 break-words">
      <PageHeader backHref="/admin/support" backLabel="Back to support"
        title={data ? `${data.ticketNumber} — ${data.subject}` : "Support ticket"}
        description={data?.description} badge={data && <StatusBadge status={data.status} />} />
      {ticket.error ? <ErrorAlert message={ticket.error.message} onRetry={() => void ticket.refetch()} /> : !data ? (
        <LoadingState label="Loading ticket…" />
      ) : (
        <>
          <p className="text-sm">{data.category} · <StatusBadge status={data.priority} /> · Assigned to {data.assignedTo ?? "—"}</p>
          <SupportSlaPanel ticket={data} />
          {manage && data.status !== "CLOSED" && <ManageTicket tenantId={tenantId} ticket={data} />}
          {manage && data.status !== "CLOSED" && <AssignTicket tenantId={tenantId} ticket={data} />}
          <TicketLinks tenantId={tenantId} ticketId={ticketId} manage={manage} />
          <TicketConversation tenantId={tenantId} ticketId={ticketId} status={data.status} manage={manage} />
          <section className="panel space-y-4">
            <h2 className="font-semibold">Status history</h2>
            {history.error ? <ErrorAlert message={history.error.message} onRetry={() => void history.refetch()} />
              : history.isPending ? <LoadingState /> : (
                <AuditTimeline events={history.data.map((row) => ({
                  id: row.id, timestamp: row.changedAt, actor: row.changedBy, detail: row.notes,
                  title: row.fromStatus ? `${row.fromStatus} →` : "Created", status: row.toStatus,
                }))} />
              )}
          </section>
        </>
      )}
    </div>
  );
}

const changeSchema = z.object({ action: z.string().min(1, "Choose an action."), notes: z.string().trim() });
const assignSchema = z.object({ assignedTo: z.string().min(1, "Choose a staff member.") });
const priorities = ["LOW", "NORMAL", "HIGH", "URGENT"];

function ManageTicket({ tenantId, ticket }: { tenantId: string; ticket: SupportTicket }) {
  const client = useQueryClient();
  const change = useMutation({
    mutationFn: ({ action, notes }: z.infer<typeof changeSchema>) => {
      const [kind, value] = action.split(":");
      return kind === "status"
        ? updateSupportTicketStatus(tenantId, ticket.id, value, notes)
        : escalateSupportTicketPriority(tenantId, ticket.id, value, notes);
    },
    onSuccess: () => client.invalidateQueries({ queryKey: ["support", tenantId] }),
  });
  const statuses = ticket.status === "RESOLVED" ? ["IN_PROGRESS", "CLOSED"]
    : ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"].filter((s) => s !== ticket.status);
  const higher = ticket.status === "RESOLVED" ? [] : priorities.slice(priorities.indexOf(ticket.priority) + 1);
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Manage ticket</h2>
      <SuccessBanner message={change.isSuccess ? "Ticket updated." : null} />
      <ErrorAlert message={change.error?.message} />
      <DynamicForm key={`${ticket.status}:${ticket.priority}`} schema={changeSchema} busy={change.isPending}
        submitLabel="Apply change" onSubmit={(values) => change.mutate(values)} fields={[
          { name: "action", type: "select", label: "Action", options: [
            ...statuses.map((s) => ({ value: `status:${s}`, label: `Set status to ${s}` })),
            ...higher.map((p) => ({ value: `priority:${p}`, label: `Escalate priority to ${p}` })),
          ] },
          { name: "notes", type: "text", label: "Notes (optional)" },
        ]} />
    </section>
  );
}

function AssignTicket({ tenantId, ticket }: { tenantId: string; ticket: SupportTicket }) {
  const client = useQueryClient();
  const members = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
  });
  const assign = useMutation({
    mutationFn: (assignedTo: string) => assignSupportTicket(tenantId, ticket.id, assignedTo),
    onSuccess: () => client.invalidateQueries({ queryKey: ["support", tenantId] }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Assign ticket</h2>
      <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
      <ErrorAlert message={assign.error?.message} />
      <SuccessBanner message={assign.isSuccess ? "Ticket assigned." : null} />
      {members.data?.length ? (
        <DynamicForm key={ticket.assignedTo ?? "unassigned"} schema={assignSchema} busy={assign.isPending}
          submitLabel="Assign" defaultValues={{ assignedTo: ticket.assignedTo ?? "" }}
          onSubmit={(values) => assign.mutate(values.assignedTo)} fields={[
            { name: "assignedTo", type: "select", label: "Staff member", colSpan: 2, options: members.data.map((member) => ({
              value: member.id, label: member.fullName || member.email || member.id,
            })) },
          ]} />
      ) : members.isSuccess ? <p className="text-sm text-slate-600">No tenant members available to assign.</p> : null}
    </section>
  );
}
