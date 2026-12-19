"use client";

import { EmptyState, ErrorAlert, LoadingState, PageHeader, StatisticsCard, StatusBadge } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Refresh } from "@/features/monitoring/indicators";
import { fetchTenantWorkload } from "@/lib/api/tenant-workload";
import { Permission } from "@/lib/permissions";
import { formatNumber } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";

const labels: Record<string, string> = {
  customers: "Customers",
  serviceConnections: "Service connections",
  devices: "Devices",
  tenantMemberships: "Active memberships",
};

export default function TenantWorkloadPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Workload & quotas" description="Check usage against your utility’s limits. Contact a platform operator to change a quota." />
      <TenantAccess permission={Permission.tenantSettingsRead}>
        {(tenantId) => <Workload tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function Workload({ tenantId }: { tenantId: string }) {
  const query = useQuery({
    queryKey: ["tenant-workload", tenantId],
    queryFn: ({ signal }) => fetchTenantWorkload(tenantId, signal),
    retry: false,
  });
  if (query.isError) return <ErrorAlert message="Could not load workload." onRetry={() => void query.refetch()} />;
  if (!query.data) return <LoadingState label="Loading workload…" />;
  const { resources } = query.data;
  return (
    <>
      <div className="flex items-center justify-between gap-2">
        <h2 className="font-semibold">Resource usage</h2>
        <Refresh busy={query.isFetching} onClick={() => void query.refetch()} />
      </div>
      {!resources.length && <EmptyState title="No usage data" />}
      <div className="grid gap-4 sm:grid-cols-2">
        {resources.map(({ resource, usage, limit, utilizationPercent, status }) => (
          <div key={resource} className="panel">
            <StatisticsCard className="h-auto border-0 p-0 shadow-none sm:p-0"
              label={labels[resource] ?? resource}
              value={`${formatNumber(usage)} ${limit === null ? "" : `/ ${formatNumber(limit)}`}`}
              subtitle={utilizationPercent === null ? "No limit" : `${formatNumber(utilizationPercent, 1)}% used`} />
            <div className="mt-4 flex items-center gap-3">
              {utilizationPercent !== null && (
                <progress max={100} value={Math.min(100, utilizationPercent)} aria-label={labels[resource] ?? resource}
                  className={`h-3 min-w-0 flex-1 ${status === "AT_LIMIT" ? "accent-rose-600" : status === "NEAR_LIMIT" ? "accent-amber-500" : "accent-teal-600"}`} />
              )}
              <StatusBadge status={status} tone={status === "AT_LIMIT" ? "rose" : status === "NEAR_LIMIT" ? "amber" : "emerald"} />
            </div>
          </div>
        ))}
      </div>
    </>
  );
}
