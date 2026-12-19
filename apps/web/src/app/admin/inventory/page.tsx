"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { InventoryWorkspace } from "@/features/inventory/inventory-workspace";
import { Permission } from "@/lib/permissions";

export default function InventoryAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Inventory" description="Browse the catalog, record stock movements and review physical counts." />
      <TenantAccess permission={Permission.inventoryItemRead}>
        {(tenantId) => <InventoryWorkspace tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
