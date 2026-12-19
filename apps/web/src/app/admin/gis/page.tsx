"use client";

import { PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { GeographicAssets } from "@/features/gis/geographic-assets";
import { Permission } from "@/lib/permissions";

export default function GisAdminPage() {
  return (
    <div className="space-y-6">
      <PageHeader title="Geographic assets" description="Explore the network, inspect service boundaries and correct point locations." />
      <TenantAccess permission={Permission.gisAssetRead}>
        {(tenantId) => <GeographicAssets tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}
