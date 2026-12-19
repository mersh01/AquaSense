"use client";

import { TenantAccess } from "@/components/shared/tenant-access";
import { WorkOrderDetail } from "@/features/maintenance/work-order-detail";
import { Permission } from "@/lib/permissions";
import { useParams } from "next/navigation";

export default function WorkOrderDetailPage() {
  const { id } = useParams<{ id: string }>();
  return (
    <TenantAccess permission={Permission.maintenanceWorkOrderRead}>
      {(tenantId) => <WorkOrderDetail key={id} tenantId={tenantId} id={id} />}
    </TenantAccess>
  );
}
