"use client";

import { ChartContainer, DataTable, EmptyState, ErrorAlert, LoadingState, PageHeader, StatisticsCard } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Definitions, Refresh } from "@/features/monitoring/indicators";
import { getNationalIndicatorsForTenant, type NationalIndicatorsReport } from "@/lib/api/reports";
import { Permission } from "@/lib/permissions";
import { formatDateTime, formatNumber } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";

const columns: ColumnDef<NationalIndicatorsReport["tenants"][number]>[] = [
  { accessorKey: "tenantName", header: "Tenant" },
  { accessorKey: "tenantCode", header: "Code" },
  { accessorKey: "totalCustomers", header: "Customers" },
  { accessorKey: "activeConnections", header: "Active connections" },
  { accessorKey: "installedMeters", header: "Installed meters" },
  { accessorKey: "openAlertCount", header: "Open alerts" },
  { accessorKey: "outstandingBilledAmount", header: "Outstanding (local)" },
];

export default function NationalReportsPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="National reports" description="Aggregated results for utilities participating in national reporting." />
      <TenantAccess permission={Permission.reportNationalRead}>
        {(tenantId) => <NationalReport tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function NationalReport({ tenantId }: { tenantId: string }) {
  const query = useQuery({
    queryKey: ["national-indicators", tenantId],
    queryFn: ({ signal }) => getNationalIndicatorsForTenant(tenantId, signal),
    retry: false,
  });
  if (query.isError) return <ErrorAlert message="National indicators unavailable." onRetry={() => void query.refetch()} />;
  if (!query.data) return <LoadingState label="Loading national indicators…" />;
  const { totals, tenants, computedAt, participatingTenantCount, currencyNote, metricDefinitions, coverageDescription } = query.data;
  return (
    <>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-slate-600">Updated {formatDateTime(computedAt)}</p>
        <Refresh busy={query.isFetching} onClick={() => void query.refetch()} />
      </div>
      {!participatingTenantCount ? <EmptyState title="No participating utilities" /> : (
        <>
          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
            <StatisticsCard label="Participating tenants" value={formatNumber(participatingTenantCount)} />
            <StatisticsCard label="Customers" value={formatNumber(totals.totalCustomers)} />
            <StatisticsCard label="Active connections" value={formatNumber(totals.activeConnections)} />
            <StatisticsCard label="Open alerts" value={formatNumber(totals.openAlertCount)} />
          </div>
          <ChartContainer className="panel" title="Network totals" data={[
            { label: "Total connections", value: totals.totalConnections },
            { label: "Active connections", value: totals.activeConnections, colorClass: "bg-teal-600" },
            { label: "Installed meters", value: totals.installedMeters, colorClass: "bg-indigo-500" },
          ]} />
          <section className="space-y-3">
            <h2 className="text-lg font-semibold">Participating utilities</h2>
            <p className="text-sm text-slate-600">{coverageDescription}</p>
            <p className="rounded-lg bg-amber-50 p-3 text-sm text-amber-900">
              Outstanding: {totals.outstandingBilledAmount} · {currencyNote || "Tenant-local amounts, not converted to a common currency."}
            </p>
            <DataTable columns={columns} data={tenants} searchPlaceholder="Filter participating utilities…" />
          </section>
          <Definitions metrics={metricDefinitions} />
        </>
      )}
    </>
  );
}
