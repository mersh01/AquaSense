"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { DeviceRegistry } from "@/features/devices/registry";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";

export default function DevicesAdminPage() {
  const { can } = useTenantPermissions(useActiveTenantId());
  return (
    <div className="space-y-6">
      <PageHeader title="Devices" description="Open a meter by serial number to review installation, credentials and readings." />
      <TenantAccess permission={Permission.deviceRead}>
        {(tenantId) => <DeviceRegistry tenantId={tenantId} can={can} />}
      </TenantAccess>
    </div>
  );
}
