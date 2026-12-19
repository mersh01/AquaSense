"use client";

import { ConfirmationDialog, ErrorAlert, LoadingState, SuccessBanner } from "@/components/shared";
import type { Device } from "@/lib/api/devices";
import { linkSerialUnitToDevice, listSerialUnits } from "@/lib/api/inventory";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

export function SerialLink({ tenantId, device }: { tenantId: string; device: Device }) {
  const client = useQueryClient();
  const [selected, setSelected] = useState<{ id: string; issue: boolean }>();
  const queryKey = ["installation-stock", tenantId, device.serialNumber];
  const serials = useQuery({
    queryKey,
    queryFn: () => listSerialUnits(tenantId, 0, 20, { q: device.serialNumber, status: "IN_STOCK" }),
    select: (page) => page.content.filter((row) => row.serialNumber === device.serialNumber && row.status === "IN_STOCK"),
  });
  const link = useMutation({
    mutationFn: ({ id, issue }: { id: string; issue: boolean }) =>
      linkSerialUnitToDevice(tenantId, id, device.id, issue),
    onSuccess: () => {
      setSelected(undefined);
      return client.invalidateQueries({ queryKey });
    },
  });
  return (
    <section className="panel space-y-3 text-sm">
      <h2 className="text-base font-semibold">Inventory serial link</h2>
      <ErrorAlert message={serials.error?.message} onRetry={() => void serials.refetch()} />
      <SuccessBanner message={link.isSuccess ? "Serial linked to device." : null} />
      {serials.isLoading && <LoadingState />}
      {serials.data?.length === 0 && <p>No matching in-stock serial units found.</p>}
      {serials.data?.map((row) => <div key={row.id} className="flex flex-wrap gap-3">
        {row.serialNumber} ({row.status})
        {row.deviceId === device.id ? <span>Prepared for field work</span> : <>
          <button className="text-sky-800 hover:underline" disabled={link.isPending || !!row.deviceId}
            onClick={() => { link.reset(); setSelected({ id: row.id, issue: false }); }}>Prepare for field work</button>
          <button className="text-sky-800 hover:underline" disabled={link.isPending || !!row.deviceId}
            onClick={() => { link.reset(); setSelected({ id: row.id, issue: true }); }}>Link to device</button>
        </>}
      </div>)}
      {selected && <ConfirmationDialog open
        title={selected.issue ? "Issue serialized stock?" : "Prepare for field work?"}
        confirmLabel={selected.issue ? "Link to device" : "Prepare meter"}
        description={selected.issue
          ? `This will issue ${device.serialNumber} from inventory and mark it installed.`
          : `Link ${device.serialNumber} without issuing stock. It stays in inventory for authorized field assignments.`}
        error={link.error?.message} busy={link.isPending} onCancel={() => setSelected(undefined)} onConfirm={() => link.mutate(selected)} />}
    </section>
  );
}
