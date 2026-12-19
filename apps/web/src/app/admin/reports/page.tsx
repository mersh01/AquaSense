"use client";

import { ErrorAlert, OrganizationSelector, PageHeader } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Indicators } from "@/features/monitoring/indicators";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";

export default function ReportsAdminPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Operational reports" description="Compare network coverage and billing across your organization." />
      <TenantAccess permission={Permission.reportDashboardRead}>
        {(tenantId) => <ScopedReport tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function ScopedReport({ tenantId }: { tenantId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const [unitId, setUnitId] = useState<string | null>(null);
  const canList = can(Permission.organizationRead);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: canList,
    retry: false,
  });
  return (
    <div className="space-y-4">
      {canList && (
        <label className="block max-w-sm space-y-1 text-sm font-medium">
          <span>Organization</span>
          <OrganizationSelector units={units.data ?? []} value={unitId} disabled={units.isLoading}
            emptyLabel="All organization units" onChange={setUnitId} />
        </label>
      )}
      {canList && units.isError && (
        <ErrorAlert message="Could not load the organization list." onRetry={() => void units.refetch()} />
      )}
      <Indicators tenantId={tenantId} unitId={canList && unitId ? unitId : undefined} detail />
    </div>
  );
}
