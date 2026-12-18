"use client";

import { StatusBadge } from "@/components/shared/status-badge";
import { listAlerts, type OperationalAlert } from "@/lib/api/alerts";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { Bell } from "lucide-react";
import Link from "next/link";
import { useEffect, useRef, useState } from "react";

export function NotificationCenter() {
  const [open, setOpen] = useState(false);
  const tenantId = useActiveTenantId();
  const ref = useRef<HTMLDivElement>(null);

  const alertsQuery = useQuery({
    queryKey: ["open-alerts-bell", tenantId],
    queryFn: () => listAlerts(tenantId!, "OPEN", "", 0, 5),
    enabled: Boolean(tenantId),
    retry: false,
  });

  const alerts: OperationalAlert[] = alertsQuery.data?.content ?? [];
  const totalOpen = alertsQuery.data?.totalElements ?? alerts.length;

  useEffect(() => {
    function handleOutside(event: MouseEvent) {
      if (ref.current && !ref.current.contains(event.target as Node)) {
        setOpen(false);
      }
    }
    document.addEventListener("mousedown", handleOutside);
    return () => document.removeEventListener("mousedown", handleOutside);
  }, []);

  if (!tenantId) return null;

  return (
    <div ref={ref} className="relative">
      <button
        type="button"
        onClick={() => setOpen((prev) => !prev)}
        className="relative rounded-md p-1.5 text-slate-600 hover:bg-slate-100 hover:text-slate-900"
        aria-label="Open notifications"
      >
        <Bell className="h-4 w-4" />
        {totalOpen > 0 ? (
          <span className="absolute right-0.5 top-0.5 flex h-3.5 min-w-[14px] items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-semibold text-white">
            {totalOpen > 99 ? "99+" : totalOpen}
          </span>
        ) : null}
      </button>

      {open ? (
        <div className="absolute right-0 z-50 mt-2 w-80 rounded-lg border border-slate-200 bg-white shadow-xl">
          <div className="flex items-center justify-between border-b border-slate-100 px-3 py-2.5">
            <span className="text-xs font-semibold uppercase tracking-wide text-slate-600">
              Open Alerts ({totalOpen})
            </span>
            <Link
              href="/admin/alerts"
              onClick={() => setOpen(false)}
              className="text-xs font-medium text-sky-700 hover:underline"
            >
              View all
            </Link>
          </div>
          {alerts.length === 0 ? (
            <p className="px-3 py-4 text-center text-xs text-slate-500">
              No open alerts for the active tenant.
            </p>
          ) : (
            <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto">
              {alerts.map((alert) => (
                <li key={alert.id} className="px-3 py-2.5 hover:bg-slate-50">
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-xs font-semibold text-slate-900">
                      {alert.title}
                    </span>
                    <StatusBadge status={alert.severity} />
                  </div>
                  {alert.description ? (
                    <p className="mt-0.5 line-clamp-2 text-xs text-slate-600">
                      {alert.description}
                    </p>
                  ) : null}
                  <p className="mt-1 text-[11px] text-slate-400">
                    {formatDateTime(alert.lastOccurredAt)} · ×{alert.occurrenceCount}
                  </p>
                </li>
              ))}
            </ul>
          )}
        </div>
      ) : null}
    </div>
  );
}
