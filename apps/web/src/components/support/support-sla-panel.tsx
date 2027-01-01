"use client";

import type { SupportTicket } from "@/lib/api/support";
import { useLocaleFormatters } from "@/i18n/format";
import { useTranslations } from "next-intl";

function isOverdue(due: string | null | undefined, completedAt: string | null | undefined): boolean {
  if (!due || completedAt) {
    return false;
  }
  return new Date(due).getTime() < Date.now();
}

export function SupportSlaPanel({ ticket }: { ticket: SupportTicket }) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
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
      <h2 className="text-lg font-medium text-slate-800">{t("support.slaTargets")}</h2>
      <dl className="mt-3 grid gap-3 text-sm sm:grid-cols-2">
        <div>
          <dt className="text-slate-500">{t("support.firstResponseDue")}</dt>
          <dd className={`font-medium ${responseOverdue ? "text-amber-900" : "text-slate-900"}`}>
            {formatDateTime(ticket.slaResponseDueAt)}
            {responseOverdue ? t("support.overdueSuffix") : ""}
          </dd>
        </div>
        <div>
          <dt className="text-slate-500">{t("support.firstResponded")}</dt>
          <dd className="font-medium text-slate-900">{formatDateTime(ticket.firstRespondedAt)}</dd>
        </div>
        <div>
          <dt className="text-slate-500">{t("support.resolutionDue")}</dt>
          <dd className={`font-medium ${resolutionOverdue ? "text-amber-900" : "text-slate-900"}`}>
            {formatDateTime(ticket.slaResolutionDueAt)}
            {resolutionOverdue ? t("support.overdueSuffix") : ""}
          </dd>
        </div>
        <div>
          <dt className="text-slate-500">{t("support.resolved")}</dt>
          <dd className="font-medium text-slate-900">{formatDateTime(ticket.resolvedAt)}</dd>
        </div>
      </dl>
    </section>
  );
}
