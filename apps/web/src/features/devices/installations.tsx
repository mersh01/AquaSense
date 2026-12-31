"use client";

import { DataTable, DynamicForm, EmptyState, ErrorAlert, LoadingState, StatusBadge, SuccessBanner } from "@/components/shared";
import { listConnections } from "@/lib/api/connections";
import { installDevice, listDevices, type Device, type DeviceInstallation } from "@/lib/api/devices";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";

const installSchema = z.object({
  deviceId: z.string().min(1, "Select a device"),
  serviceConnectionId: z.string().min(1, "Select a service connection"),
  notes: z.string().trim().max(2000),
});

export function InstallMeter({ tenantId, devices }: { tenantId: string; devices: Device[] }) {
  const client = useQueryClient();
  const [deviceSearch, setDeviceSearch] = useState("");
  const [connectionSearch, setConnectionSearch] = useState("");
  const [lastInstallation, setLastInstallation] = useState("");
  const searchedDevices = useQuery({
    queryKey: ["devices", tenantId, "install-picker", deviceSearch],
    queryFn: () => listDevices(tenantId, 0, 50, deviceSearch),
  });
  const connections = useQuery({
    queryKey: ["connections", tenantId, "install-picker", connectionSearch],
    queryFn: () => listConnections(tenantId, 0, 50, { q: connectionSearch }),
  });
  const deviceRows = searchedDevices.data?.content ?? devices;
  const install = useMutation({
    mutationFn: (values: z.infer<typeof installSchema>) =>
      installDevice(tenantId, values.deviceId, values.serviceConnectionId, values.notes || undefined),
    onSuccess: (installation) => {
      setLastInstallation(installation.id);
      return Promise.all([
        client.invalidateQueries({ queryKey: ["devices", tenantId] }),
        client.invalidateQueries({ queryKey: ["installations", tenantId] }),
      ]);
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Install on connection</h2>
      <p className="text-sm text-slate-600">Search for a device and its service connection.</p>
      <ErrorAlert message={connections.error?.message ?? searchedDevices.error?.message} onRetry={() => {
        void connections.refetch();
        void searchedDevices.refetch();
      }} />
      <ErrorAlert message={install.error?.message} />
      <SuccessBanner message={install.isSuccess ? "Meter installed." : null} />
      {(connections.isLoading || searchedDevices.isLoading) && <LoadingState />}
      {connections.data && (connections.data.content.length === 0 && !connectionSearch ? <EmptyState title="No service connections available." />
        : <DynamicForm key={lastInstallation} schema={installSchema} busy={install.isPending}
          submitLabel="Install meter" onSubmit={(values) => install.mutate(values)} fields={[
            { name: "deviceId", label: "Device", type: "searchable-select", placeholder: "Select device",
              onSearch: setDeviceSearch, loading: searchedDevices.isFetching, error: searchedDevices.error?.message,
              emptyMessage: "No devices match",
              options: deviceRows.map((d) => ({ value: d.id, label: `${d.serialNumber} (${d.externalDeviceId})` })) },
            { name: "serviceConnectionId", label: "Service connection", type: "searchable-select", placeholder: "Select connection",
              onSearch: setConnectionSearch, loading: connections.isFetching, error: connections.error?.message,
              emptyMessage: "No connections match",
              options: connections.data.content.map((c) => ({ value: c.id, label: `${c.connectionNumber} — ${c.serviceAddress ?? c.id.slice(0, 8)}` })) },
            { name: "notes", type: "text", label: "Installation notes (optional)", colSpan: 2 },
          ]} />)}
    </section>
  );
}

export function InstallationHistory({ rows, link }: { rows: DeviceInstallation[]; link?: "devices" | "connections" }) {
  const devices = link === "devices";
  return (
    <section className="space-y-3">
      <h2 className="font-semibold">Meter installation history</h2>
      <DataTable data={rows} searchable={false} emptyMessage="No installations recorded." columns={[
        { accessorKey: devices ? "deviceId" : "serviceConnectionId", header: devices ? "Device" : "Service connection",
          cell: ({ row }) => {
            const target = devices ? row.original.deviceId : row.original.serviceConnectionId;
            return link ? <Link className="text-sky-800 hover:underline" href={`/admin/${link}/${target}`}>{target}</Link> : target;
          } },
        { accessorKey: "installedAt", header: "Installed", cell: ({ row }) => formatDateTime(row.original.installedAt) },
        { accessorKey: "installationStatus", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.installationStatus} /> },
        { accessorKey: "notes", header: "Notes" },
      ]} />
    </section>
  );
}
