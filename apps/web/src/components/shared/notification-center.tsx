"use client";

import { OpenAlerts, useOpenAlerts } from "@/features/monitoring/open-alerts";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { Bell } from "lucide-react";
import { useEffect, useRef, useState } from "react";

export function NotificationCenter() {
  const tenantId = useActiveTenantId();
  const { can } = useTenantPermissions(tenantId);
  if (!tenantId || !can(Permission.alertRead)) return null;
  return <AlertBell key={tenantId} tenantId={tenantId} />;
}

function AlertBell({ tenantId }: { tenantId: string }) {
  const [open, setOpen] = useState(false);
  const ref = useRef<HTMLDivElement>(null);
  const button = useRef<HTMLButtonElement>(null);
  const query = useOpenAlerts(tenantId, true);
  const count = query.isSuccess ? query.data.totalElements : 0;

  useEffect(() => {
    if (!open) return;
    function outside(event: PointerEvent) {
      if (!ref.current?.contains(event.target as Node)) setOpen(false);
    }
    document.addEventListener("pointerdown", outside);
    return () => document.removeEventListener("pointerdown", outside);
  }, [open]);

  return (
    <div ref={ref} className="relative" onKeyDown={(e) => {
      if (e.key === "Escape") {
        setOpen(false);
        button.current?.focus();
      }
    }}>
      <button ref={button} type="button" aria-label="Open notifications" aria-expanded={open}
        onClick={() => setOpen(!open)} className="relative flex h-10 w-10 items-center justify-center rounded-lg hover:bg-slate-100">
        <Bell size={18} />
        {count > 0 && <span className="absolute right-0 top-0 rounded-full bg-rose-600 px-1 text-[10px] font-semibold text-white">{count > 99 ? "99+" : count}</span>}
      </button>
      {open && (
        <div className="panel fixed inset-x-3 top-16 z-50 shadow-xl md:absolute md:inset-x-auto md:right-0 md:top-12 md:w-96">
          <OpenAlerts tenantId={tenantId} onNavigate={() => setOpen(false)} />
        </div>
      )}
    </div>
  );
}
