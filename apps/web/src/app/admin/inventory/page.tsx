"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { InventoryWorkspace } from "@/features/inventory/inventory-workspace";
import { Permission } from "@/lib/permissions";
import { useTranslations } from "next-intl";

export default function InventoryAdminPage() {
  const t = useTranslations();
  return (
    <div className="space-y-6">
      <PageHeader title={t("inventory.title")} />
      <TenantAccess permission={Permission.inventoryItemRead}>
        {(tenantId) => <InventoryWorkspace tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
