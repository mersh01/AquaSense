"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { InventoryWorkspace } from "@/features/inventory/inventory-workspace";
import { Permission } from "@/lib/permissions";

export default function InventoryAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Inventory"
        description="Left column: New item and stock operations (tenant administrators). Right: catalog, locations, balances, and movements. Select a utility in the header first. Without inventory.item.manage you will see lists only plus a setup notice." />
      <TenantAccess permission={Permission.inventoryItemRead}>
        {(tenantId) => <InventoryWorkspace tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
