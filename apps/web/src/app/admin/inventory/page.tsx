"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { InventoryWorkspace } from "@/features/inventory/inventory-workspace";
import { Permission } from "@/lib/permissions";

export default function InventoryAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Inventory"
        description="Left: set up items and stock. Right: browse balances and serials. Serial flow: New item → enable Track by serial number → Stock operations → Receive serial → enter serial number." />
      <TenantAccess permission={Permission.inventoryItemRead}>
        {(tenantId) => <InventoryWorkspace tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
