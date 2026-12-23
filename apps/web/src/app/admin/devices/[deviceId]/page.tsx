"use client";

import { ErrorAlert, LoadingState, PageHeader, StatusBadge } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { LocationEditor } from "@/features/connections/location-editor";
import { Credentials } from "@/features/devices/credentials";
import { DeviceUpdateForm, RemoveInstallation } from "@/features/devices/device-admin";
import { InstallationHistory } from "@/features/devices/installations";
import { ManualReadings, ManualSubmission } from "@/features/devices/manual-readings";
import { Quarantine } from "@/features/devices/quarantine";
import { Readings } from "@/features/devices/readings";
import { SerialLink } from "@/features/devices/serial-link";
import { getDevice, listDeviceInstallations, updateDeviceInstallLocation } from "@/lib/api/devices";
import { syncDeviceToMap } from "@/lib/api/gis";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useParams } from "next/navigation";

export default function DeviceDetailPage() {
  const { deviceId } = useParams<{ deviceId: string }>();
  const access = useTenantPermissions(useActiveTenantId());
  return <TenantAccess permission={Permission.deviceRead}>
    {(tenantId) => <DeviceDetail key={deviceId} tenantId={tenantId} deviceId={deviceId} access={access} />}
  </TenantAccess>;
}

function DeviceDetail({ tenantId, deviceId, access }: {
  tenantId: string; deviceId: string; access: ReturnType<typeof useTenantPermissions>;
}) {
  const { can, isFallback } = access;
  const client = useQueryClient();
  const detailKey = ["devices", tenantId, "detail", deviceId];
  const detail = useQuery({
    queryKey: detailKey,
    queryFn: () => getDevice(tenantId, deviceId),
  });
  const installations = useQuery({
    queryKey: ["installations", tenantId, "device", deviceId],
    queryFn: () => listDeviceInstallations(tenantId, deviceId),
    enabled: detail.isSuccess,
  });
  const device = detail.data;
  return (
    <div className="space-y-6">
      <PageHeader title={device ? `Device ${device.serialNumber}` : "Device detail"} backHref="/admin/devices" backLabel="Devices"
        description={device ? `${device.externalDeviceId} · ${deviceId}` : deviceId}
        badge={device && <StatusBadge status={device.status} />} />
      <ErrorAlert message={detail.error?.message} onRetry={() => void detail.refetch()} />
      {detail.isLoading && <LoadingState />}
      {device && detail.isSuccess && <>
        <ErrorAlert message={installations.error?.message} onRetry={() => void installations.refetch()} />
        {installations.isLoading && <LoadingState />}
        {installations.data && <InstallationHistory rows={installations.data} link={can(Permission.connectionRead) ? "connections" : undefined} />}
        {can(Permission.deviceInstall) && installations.data && <RemoveInstallation tenantId={tenantId} rows={installations.data} />}
        {can(Permission.deviceUpdate) && <DeviceUpdateForm tenantId={tenantId} device={device} />}
        {can(Permission.inventorySerialRead) && can(Permission.inventorySerialManage) && <SerialLink tenantId={tenantId} device={device} />}
        {can(Permission.deviceUpdate) && <LocationEditor title="Install location" latitude={device.installLatitude}
          longitude={device.installLongitude}
          save={async (position) => {
            const updated = await updateDeviceInstallLocation(tenantId, deviceId, position);
            client.setQueryData(detailKey, updated);
            await client.invalidateQueries({ queryKey: ["devices", tenantId, "registry"] });
          }}
          sync={!isFallback && can(Permission.gisAssetManage) ? () => syncDeviceToMap(tenantId, deviceId) : undefined} />}
        {can(Permission.telemetryRead) && <Readings tenantId={tenantId} deviceId={deviceId} canCorrect={can(Permission.telemetryCorrect)} />}
        {can(Permission.telemetryManualSubmit) && can(Permission.fileUpload) && <ManualSubmission tenantId={tenantId} deviceId={deviceId} />}
        {can(Permission.telemetryRead) && <>
          <ManualReadings tenantId={tenantId} deviceId={deviceId} canApprove={can(Permission.telemetryManualApprove)} />
          <Quarantine tenantId={tenantId} device={device} canReplay={can(Permission.telemetryReplay)} />
        </>}
        <Credentials tenantId={tenantId} deviceId={deviceId} canRevoke={can(Permission.deviceCredentialRevoke)} />
      </>}
    </div>
  );
}
