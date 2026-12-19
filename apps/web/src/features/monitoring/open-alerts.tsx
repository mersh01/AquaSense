"use client";

import { ErrorAlert, LoadingState } from "@/components/shared/feedback";
import { StatusBadge } from "@/components/shared/status-badge";
import { listAlerts } from "@/lib/api/alerts";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { ArrowRight } from "lucide-react";
import Link from "next/link";

export function useOpenAlerts(tenantId: string | null, enabled: boolean) {
  return useQuery({
    queryKey: ["open-alerts-bell", tenantId],
    queryFn: () => listAlerts(tenantId!, "OPEN", "", 0, 5),
    enabled: Boolean(tenantId) && enabled,
    retry: false,
  });
}

export function OpenAlerts({ tenantId, onNavigate }: { tenantId: string; onNavigate?: () => void }) {
  const query = useOpenAlerts(tenantId, true);
  return (
    <section className="min-w-0">
      <div className="flex items-center justify-between gap-2">
        <h2 className="font-semibold">Open alerts</h2>
        <Link className="inline-flex items-center gap-1 text-sm font-medium text-sky-700 hover:underline"
          href="/admin/alerts?status=OPEN" onClick={onNavigate}>View all <ArrowRight size={15} /></Link>
      </div>
      {query.isError ? (
        <ErrorAlert className="mt-3" message="Alerts unavailable." onRetry={() => void query.refetch()} />
      ) : !query.data ? <LoadingState label="Loading alerts…" /> : !query.data.content.length ? (
        <p className="py-6 text-sm text-slate-500">No open alerts for this tenant.</p>
      ) : (
        <ul className="mt-2 max-h-56 divide-y divide-slate-100 overflow-y-auto">
          {query.data.content.map((alert) => (
            <li key={alert.id} className="py-3">
              <div className="flex items-center justify-between gap-2">
                <span className="break-words text-sm font-medium">{alert.title}</span>
                <StatusBadge status={alert.severity} />
              </div>
              {alert.description && <p className="line-clamp-2 text-xs text-slate-600">{alert.description}</p>}
              <p className="mt-1 text-xs text-slate-500">{formatDateTime(alert.lastOccurredAt)} · ×{alert.occurrenceCount}</p>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
