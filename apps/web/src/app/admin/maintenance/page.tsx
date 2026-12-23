"use client";

import { EmptyState, PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Requests, WorkOrders } from "@/features/maintenance/queues";
import { Schedules } from "@/features/maintenance/schedules";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";

export default function MaintenanceAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Maintenance" description="Track service requests, dispatch work orders and plan preventive visits." />
      <TenantAccess>{(tenantId) => <Maintenance tenantId={tenantId} />}</TenantAccess>
    </div>
  );
}

function Maintenance({ tenantId }: { tenantId: string }) {
  const { can, canAny } = useTenantPermissions(tenantId);
  if (!canAny(Permission.maintenanceRequestRead, Permission.maintenanceWorkOrderRead, Permission.maintenanceScheduleRead)) {
    return <EmptyState title="Access unavailable" description="You cannot view maintenance records for this tenant." />;
  }
  const connections = can(Permission.connectionRead);
  return (
    <>
      {can(Permission.maintenanceRequestRead) && (
        <Requests tenantId={tenantId} create={connections && can(Permission.maintenanceRequestCreate)}
          dispatch={can(Permission.maintenanceWorkOrderManage)} manage={can(Permission.maintenanceRequestManage)} />
      )}
      {can(Permission.maintenanceWorkOrderRead) && <WorkOrders tenantId={tenantId} />}
      {can(Permission.maintenanceScheduleRead) && (
        <Schedules tenantId={tenantId} manage={can(Permission.maintenanceScheduleManage)} connections={connections} />
      )}
    </>
  );
}
