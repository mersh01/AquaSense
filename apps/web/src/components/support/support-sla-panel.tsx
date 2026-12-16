import type { SupportTicket } from "@/lib/api/support";

function formatInstant(value: string | null | undefined): string {
  if (!value) {
    return "—";
  }
  return new Date(value).toLocaleString();
}

function isOverdue(due: string | null | undefined, completedAt: string | null | undefined): boolean {
  if (!due || completedAt) {
    return false;
  }
  return new Date(due).getTime() < Date.now();
}

export function SupportSlaPanel({ ticket }: { ticket: SupportTicket }) {
  const responseOverdue = isOverdue(ticket.slaResponseDueAt, ticket.firstRespondedAt);
  const resolutionOverdue = isOverdue(ticket.slaResolutionDueAt, ticket.resolvedAt ?? ticket.closedAt);

  return (
    <section
      className={`rounded-lg border p-4 ${
        responseOverdue || resolutionOverdue
          ? "border-amber-300 bg-amber-50"
          : "border-slate-200 bg-white"
      }`}
    >
      <h2 className="text-lg font-medium text-slate-800">Service level targets</h2>
      <dl className="mt-3 grid gap-3 text-sm sm:grid-cols-2">
        <div>
          <dt className="text-slate-500">First response due</dt>
          <dd className={`font-medium ${responseOverdue ? "text-amber-900" : "text-slate-900"}`}>
            {formatInstant(ticket.slaResponseDueAt)}
            {responseOverdue ? " · overdue" : ""}
          </dd>
        </div>
        <div>
          <dt className="text-slate-500">First responded</dt>
          <dd className="font-medium text-slate-900">{formatInstant(ticket.firstRespondedAt)}</dd>
        </div>
        <div>
          <dt className="text-slate-500">Resolution due</dt>
          <dd className={`font-medium ${resolutionOverdue ? "text-amber-900" : "text-slate-900"}`}>
            {formatInstant(ticket.slaResolutionDueAt)}
            {resolutionOverdue ? " · overdue" : ""}
          </dd>
        </div>
        <div>
          <dt className="text-slate-500">Resolved</dt>
          <dd className="font-medium text-slate-900">{formatInstant(ticket.resolvedAt)}</dd>
        </div>
      </dl>
    </section>
  );
}