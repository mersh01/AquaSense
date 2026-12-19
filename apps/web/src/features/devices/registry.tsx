"use client";

import { ConfirmationDialog, DataTable, DynamicForm, EmptyState, ErrorAlert, LoadingState, StatusBadge, SuccessBanner } from "@/components/shared";
import { listDeviceModels, listDevices, provisionDeviceCredential, registerDevice, type Device } from "@/lib/api/devices";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";
import { InstallMeter } from "./installations";

const registrationSchema = z.object({
  deviceModelId: z.string().min(1, "Select a model"),
  serialNumber: z.string().trim().min(1, "Enter a serial number").max(150),
  externalDeviceId: z.string().trim().min(1, "Enter the external device ID").max(150),
});

function Registration({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [lastRegistered, setLastRegistered] = useState<Device>();
  const models = useQuery({
    queryKey: ["device-models", tenantId],
    queryFn: () => listDeviceModels(tenantId),
  });
  const registration = useMutation({
    mutationFn: (input: z.infer<typeof registrationSchema>) => registerDevice(tenantId, input),
    onSuccess: (device) => {
      setLastRegistered(device);
      return client.invalidateQueries({ queryKey: ["devices", tenantId] });
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">New device</h2>
      <ErrorAlert message={models.error?.message} onRetry={() => void models.refetch()} />
      <ErrorAlert message={registration.error?.message} />
      <SuccessBanner message={registration.data && `Registered ${registration.data.serialNumber}.`} />
      {models.isLoading && <LoadingState />}
      {models.data && (models.data.length ? <DynamicForm key={lastRegistered?.id} schema={registrationSchema}
        defaultValues={{ deviceModelId: lastRegistered?.deviceModelId ?? models.data[0].id }} onSubmit={(values) => registration.mutate(values)}
        busy={registration.isPending} submitLabel="Register device" fields={[
          { name: "deviceModelId", label: "Device model", type: "select", colSpan: 2,
            options: models.data.map((m) => ({ value: m.id, label: `${m.manufacturer} ${m.modelName} (${m.protocol})` })) },
          { name: "serialNumber", label: "Serial number", type: "text" },
          { name: "externalDeviceId", label: "External / MQTT device ID", type: "text" },
        ]} /> : <EmptyState title="No device models available." />)}
    </section>
  );
}

export function DeviceRegistry({ tenantId, can }: { tenantId: string; can: (code: string) => boolean }) {
  const client = useQueryClient();
  const canProvision = can(Permission.deviceCredentialProvision);
  const [page, setPage] = useState(0);
  const [pending, setPending] = useState<Device | null>(null);
  const devices = useQuery({
    queryKey: ["devices", tenantId, "registry", page],
    queryFn: () => listDevices(tenantId, page),
  });
  const provision = useMutation({
    mutationFn: (deviceId: string) => provisionDeviceCredential(tenantId, deviceId),
    onSuccess: () => {
      setPending(null);
      return client.invalidateQueries({ queryKey: ["devices", tenantId] });
    },
  });
  return (
    <>
      <ErrorAlert message={devices.error?.message} onRetry={() => void devices.refetch()} />
      <SuccessBanner message={provision.isSuccess ? "Device credential provisioned." : null} />
      {!devices.isError && <DataTable<Device> data={devices.data?.content ?? []} loading={devices.isLoading}
        emptyMessage="No devices registered." searchable={false} pageSize={50}
        serverPage={{ index: page, count: devices.data?.totalPages ?? 0, total: devices.data?.totalElements ?? 0, onChange: setPage }}
        columns={[
          { accessorKey: "serialNumber", header: "Serial", cell: ({ row }) => (
            <Link href={`/admin/devices/${row.original.id}`} className="text-sky-800 hover:underline">{row.original.serialNumber}</Link>
          ) },
          { accessorKey: "externalDeviceId", header: "External ID" },
          { accessorKey: "lastSeenAt", header: "Last seen", cell: ({ row }) => formatDateTime(row.original.lastSeenAt) },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          ...(canProvision ? [{
            id: "actions", header: "Actions", cell: ({ row }: { row: { original: Device } }) => (
              <button className="text-sky-800 hover:underline" disabled={provision.isPending}
                onClick={() => { provision.reset(); setPending(row.original); }}>Provision</button>
            ),
          }] : []),
        ]} />}
      {canProvision && pending && <ConfirmationDialog open title="Provision credential?" confirmLabel="Provision credential"
        description={`Provision an MQTT credential for ${pending.serialNumber}?`} busy={provision.isPending}
        error={provision.error?.message} onCancel={() => setPending(null)} onConfirm={() => provision.mutate(pending.id)} />}
      <div className="grid items-start gap-5 xl:grid-cols-2">
        {can(Permission.deviceCreate) && <Registration tenantId={tenantId} />}
        {can(Permission.deviceInstall) && can(Permission.connectionRead) && devices.data?.content.length ?
          <InstallMeter key={page} tenantId={tenantId} devices={devices.data.content} /> : null}
      </div>
    </>
  );
}
