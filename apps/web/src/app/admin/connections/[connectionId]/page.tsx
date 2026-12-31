"use client";

import { ErrorAlert, LoadingState, PageHeader, StatisticsCard, StatusBadge } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { Assignments } from "@/features/connections/assignments";
import { AssignmentSnapshot, ConnectionAddressForm } from "@/features/connections/connection-details";
import { ConnectionRegisteredMaterials } from "@/features/connections/connection-materials";
import { LocationEditor } from "@/features/connections/location-editor";
import { StatusHistory } from "@/features/connections/status";
import { InstallationHistory } from "@/features/devices/installations";
import { getConnection, updateConnectionServiceLocation } from "@/lib/api/connections";
import { listOrganizationUnits } from "@/lib/api/organization";
import { listConnectionInstallations } from "@/lib/api/devices";
import { syncServiceConnectionToMap } from "@/lib/api/gis";
import { getConsumptionTotals } from "@/lib/api/telemetry";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useParams } from "next/navigation";

export default function ConnectionDetailPage() {
  const { connectionId } = useParams<{ connectionId: string }>();
  const { can } = useTenantPermissions(useActiveTenantId());
  return <TenantAccess permission={Permission.connectionRead}>
    {(tenantId) => <ConnectionDetail key={connectionId} tenantId={tenantId} connectionId={connectionId} can={can} />}
  </TenantAccess>;
}

function ConnectionDetail({ tenantId, connectionId, can }: {
  tenantId: string; connectionId: string; can: (code: string) => boolean;
}) {
  const client = useQueryClient();
  const detail = useQuery({
    queryKey: ["connections", tenantId, "detail", connectionId],
    queryFn: () => getConnection(tenantId, connectionId),
  });
  const installations = useQuery({
    queryKey: ["installations", tenantId, "connection", connectionId],
    queryFn: () => listConnectionInstallations(tenantId, connectionId),
    enabled: detail.isSuccess && can(Permission.deviceRead),
  });
  const active = can(Permission.deviceRead) && installations.data?.find((row) => row.installationStatus === "ACTIVE");
  const totals = useQuery({
    queryKey: ["consumption", tenantId, connectionId, active && active.id],
    queryFn: () => {
      const to = new Date();
      const from = new Date(to);
      from.setUTCDate(from.getUTCDate() - 90);
      return getConsumptionTotals(tenantId, { serviceConnectionId: connectionId }, from.toISOString(), to.toISOString());
    },
    enabled: detail.isSuccess && Boolean(active) && can(Permission.telemetryRead),
  });
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: can(Permission.organizationRead),
  });
  const item = detail.data;
  const unit = units.data?.find((entry) => entry.id === item?.organizationUnitId);
  return (
    <div className="space-y-6">
      <PageHeader title={item ? `Connection ${item.connectionNumber}` : "Service connection"}
        backHref="/admin/connections" backLabel="Connections" description={item?.serviceAddress ?? item?.connectionNumber}
        badge={item && <StatusBadge status={item.status} />} />
      <ErrorAlert message={detail.error?.message} onRetry={() => void detail.refetch()} />
      {detail.isLoading && <LoadingState />}
      {item && detail.isSuccess && <>
        <p className="break-words text-sm text-slate-600">Organization unit: {unit ? `${unit.code} — ${unit.name}` : "Assigned unit"}
          {item.serviceAddress && ` · ${item.serviceAddress}`}</p>
        <div className="grid gap-4 sm:grid-cols-3">
          <StatisticsCard label="Service type" value={item.serviceType} />
          {can(Permission.deviceRead) && installations.data && <StatisticsCard label="Linked installations" value={installations.data.length} />}
          {active && can(Permission.telemetryRead) && totals.data && <StatisticsCard label="Billable consumption (90d)" tone="sky"
            value={`${totals.data.billableConsumption} ${totals.data.unit ?? ""}`} />}
        </div>
        <ErrorAlert message={totals.error?.message} onRetry={() => void totals.refetch()} />
        {can(Permission.connectionUpdate) && <ConnectionAddressForm tenantId={tenantId} connection={item} />}
        <AssignmentSnapshot tenantId={tenantId} connectionId={connectionId} />
        {can(Permission.connectionUpdate) && <LocationEditor title="Service location" latitude={item.serviceLatitude}
          longitude={item.serviceLongitude} save={async (position) => {
            await updateConnectionServiceLocation(tenantId, connectionId, position);
            await client.invalidateQueries({ queryKey: ["connections", tenantId] });
          }} sync={can(Permission.gisAssetManage) ? () => syncServiceConnectionToMap(tenantId, connectionId) : undefined} />}
        {can(Permission.deviceRead) && <>
          <ErrorAlert message={installations.error?.message} onRetry={() => void installations.refetch()} />
          {installations.isLoading && <LoadingState />}
          {installations.data && <InstallationHistory rows={installations.data} link="devices" />}
        </>}
        {can(Permission.connectionUpdate) && <Assignments key={item.organizationUnitId} tenantId={tenantId} connection={item}
          readUnits={can(Permission.organizationRead)} readBoundaries={can(Permission.gisBoundaryRead)} />}
        <StatusHistory tenantId={tenantId} connectionId={connectionId} />
        {can(Permission.inventoryMaterialRead) && (
          <ConnectionRegisteredMaterials tenantId={tenantId} connectionId={connectionId} />
        )}
      </>}
    </div>
  );
}
