"use client";

import { StatusBadge } from "@/components/shared/status-badge";
import { formatDateTime } from "@/lib/utils";

export type TimelineEvent = {
  id: string;
  timestamp: string;
  title: string;
  status?: string | null;
  actor?: string | null;
  detail?: string | null;
};

export type AuditTimelineProps = {
  events: TimelineEvent[];
  emptyMessage?: string;
};

export function AuditTimeline({
  events,
  emptyMessage = "No history recorded yet.",
}: AuditTimelineProps) {
  if (events.length === 0) {
    return <p className="text-sm text-slate-500">{emptyMessage}</p>;
  }

  return (
    <ol className="relative space-y-4 border-l border-slate-200 pl-4">
      {events.map((event) => (
        <li key={event.id} className="relative">
          <span className="absolute -left-[21px] top-1.5 h-2.5 w-2.5 rounded-full border border-white bg-sky-600" />
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-sm font-medium text-slate-900">{event.title}</span>
            {event.status ? <StatusBadge status={event.status} /> : null}
          </div>
          <p className="mt-0.5 text-xs text-slate-500">
            {formatDateTime(event.timestamp)}
            {event.actor ? ` · ${event.actor}` : ""}
          </p>
          {event.detail ? <p className="mt-1 text-xs text-slate-700">{event.detail}</p> : null}
        </li>
      ))}
    </ol>
  );
}
