"use client";

import { ConfirmationDialog, DataTable, ErrorAlert, SuccessBanner } from "@/components/shared";
import { listDeviceCredentials, revokeDeviceCredential, type DeviceCredential } from "@/lib/api/devices";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

export function Credentials({ tenantId, deviceId, canRevoke }: {
  tenantId: string; deviceId: string; canRevoke: boolean;
}) {
  const client = useQueryClient();
  const [pending, setPending] = useState<DeviceCredential | null>(null);
  const queryKey = ["devices", tenantId, "credentials", deviceId];
  const credentials = useQuery({
    queryKey, queryFn: () => listDeviceCredentials(tenantId, deviceId),
  });
  const revoke = useMutation({
    mutationFn: (id: string) => revokeDeviceCredential(tenantId, deviceId, id),
    onSuccess: () => {
      setPending(null);
      return client.invalidateQueries({ queryKey });
    },
  });
  return (
    <section className="space-y-3">
      <h2 className="font-semibold">Credentials</h2>
      <ErrorAlert message={credentials.error?.message} onRetry={() => void credentials.refetch()} />
      <SuccessBanner message={revoke.isSuccess ? "Credential revoked." : null} />
      {!credentials.isError && <DataTable<DeviceCredential> data={credentials.data ?? []} loading={credentials.isLoading}
        searchable={false} emptyMessage="No credentials provisioned." columns={[
          { accessorKey: "credentialType", header: "Type" },
          { accessorKey: "createdAt", header: "Created", cell: ({ row }) => formatDateTime(row.original.createdAt) },
          { accessorKey: "revokedAt", header: "Revoked", cell: ({ row }) => formatDateTime(row.original.revokedAt) },
          { id: "actions", header: "Actions", cell: ({ row }) => canRevoke && !row.original.revokedAt ?
            <button className="text-rose-800 hover:underline" disabled={revoke.isPending}
              onClick={() => { revoke.reset(); setPending(row.original); }}>Revoke</button> : "—" },
        ]} />}
      {canRevoke && pending && <ConfirmationDialog open destructive title="Revoke credential?" confirmLabel="Revoke credential"
        description={`Revoke the ${pending.credentialType} credential created ${formatDateTime(pending.createdAt)}?`}
        error={revoke.error?.message} busy={revoke.isPending} onCancel={() => setPending(null)} onConfirm={() => revoke.mutate(pending.id)} />}
    </section>
  );
}
