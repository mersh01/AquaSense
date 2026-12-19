"use client";

import { DataTable, DynamicForm, EmptyState, ErrorAlert, LoadingState, StatusBadge, SuccessBanner } from "@/components/shared";
import { listConnections } from "@/lib/api/connections";
import { installDevice, type Device, type DeviceInstallation } from "@/lib/api/devices";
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
  const [page, setPage] = useState(0);
  const [lastInstallation, setLastInstallation] = useState("");
  const connections = useQuery({
    queryKey: ["connections", tenantId, "install-picker", page],
    queryFn: () => listConnections(tenantId, page, 50),
  });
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
      <p className="text-sm text-slate-600">Choose a device from the current registry page and its service connection.</p>
      <ErrorAlert message={connections.error?.message} onRetry={() => void connections.refetch()} />
      <ErrorAlert message={install.error?.message} />
      <SuccessBanner message={install.isSuccess ? "Meter installed." : null} />
      {connections.isLoading && <LoadingState />}
      {connections.data && connections.data.totalPages > 1 && (
        <div className="flex items-center gap-3 text-xs">
          <button disabled={install.isPending || page === 0} onClick={() => setPage(page - 1)}>Previous connections</button>
          <span>{page + 1} / {connections.data.totalPages}</span>
          <button disabled={install.isPending || page + 1 >= connections.data.totalPages} onClick={() => setPage(page + 1)}>Next connections</button>
        </div>
      )}
      {connections.data && (connections.data.content.length === 0 ? <EmptyState title="No service connections available." />
        : <DynamicForm key={`${page}-${lastInstallation}`} schema={installSchema} busy={install.isPending}
          submitLabel="Install meter" onSubmit={(values) => install.mutate(values)} fields={[
            { name: "deviceId", label: "Device", type: "searchable-select", placeholder: "Select device",
              options: devices.map((d) => ({ value: d.id, label: `${d.serialNumber} (${d.externalDeviceId})` })) },
            { name: "serviceConnectionId", label: "Service connection", type: "searchable-select", placeholder: "Select connection",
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
