"use client";

import { EmptyState, PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Requests, WorkOrders } from "@/features/maintenance/queues";
import { Schedules } from "@/features/maintenance/schedules";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMemo, useState } from "react";

export default function MaintenanceAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Maintenance" />
      <TenantAccess>{(tenantId) => <Maintenance tenantId={tenantId} />}</TenantAccess>
    </div>
  );
}

function Maintenance({ tenantId }: { tenantId: string }) {
  const { can, canAny } = useTenantPermissions(tenantId);
  const connections = can(Permission.connectionRead);
  const tabs = useMemo(() => {
    const next: { id: "requests" | "orders" | "schedules"; label: string }[] = [];
    if (can(Permission.maintenanceRequestRead)) next.push({ id: "requests", label: "Requests" });
    if (can(Permission.maintenanceWorkOrderRead)) next.push({ id: "orders", label: "Work orders" });
    if (can(Permission.maintenanceScheduleRead)) next.push({ id: "schedules", label: "Schedules" });
    return next;
  }, [can]);
  const [tab, setTab] = useState<"requests" | "orders" | "schedules" | null>(null);
  if (!canAny(Permission.maintenanceRequestRead, Permission.maintenanceWorkOrderRead, Permission.maintenanceScheduleRead)) {
    return <EmptyState title="Access unavailable" />;
  }
  const active = tab && tabs.some((entry) => entry.id === tab) ? tab : tabs[0]?.id;
  return (
    <div className="space-y-5">
      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Maintenance">
        {tabs.map((entry) => (
          <button key={entry.id} type="button" role="tab" aria-selected={active === entry.id}
            className={`control ${active === entry.id ? "bg-sky-100" : ""}`}
            onClick={() => setTab(entry.id)}>{entry.label}</button>
        ))}
      </div>
      {active === "requests" && (
        <Requests tenantId={tenantId} create={connections && can(Permission.maintenanceRequestCreate)}
          dispatch={can(Permission.maintenanceWorkOrderManage)} manage={can(Permission.maintenanceRequestManage)} />
      )}
      {active === "orders" && <WorkOrders tenantId={tenantId} />}
      {active === "schedules" && (
        <Schedules tenantId={tenantId} manage={can(Permission.maintenanceScheduleManage)} connections={connections} />
      )}
    </div>
  );
}
