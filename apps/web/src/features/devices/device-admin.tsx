"use client";

import { ConfirmationDialog, DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import { removeDeviceInstallation, updateDevice, type Device, type DeviceInstallation } from "@/lib/api/devices";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const deviceSchema = z.object({
  status: z.enum(["REGISTERED", "PROVISIONED", "ACTIVE", "INACTIVE", "DECOMMISSIONED"]),
  firmwareVersion: z.string().trim().max(100),
});

export function DeviceUpdateForm({ tenantId, device }: { tenantId: string; device: Device }) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof deviceSchema>) => updateDevice(tenantId, device.id, {
      status: input.status, firmwareVersion: input.firmwareVersion || undefined,
    }),
    onSuccess: (updated) => {
      client.setQueryData(["devices", tenantId, "detail", device.id], updated);
      return client.invalidateQueries({ queryKey: ["devices", tenantId] });
    },
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Device registry</h2>
      <SuccessBanner message={save.isSuccess ? "Device updated." : null} />
      <ErrorAlert message={save.error?.message} />
      <DynamicForm key={`${device.status}-${device.firmwareVersion}`} schema={deviceSchema}
        defaultValues={{
          status: device.status as z.infer<typeof deviceSchema>["status"],
          firmwareVersion: device.firmwareVersion ?? "",
        }}
        busy={save.isPending} submitLabel="Save device" onSubmit={(values) => save.mutate(values)}
        fields={[
          { name: "status", label: "Status", type: "select", options: deviceSchema.shape.status.options.map((value) => ({ value, label: value })) },
          { name: "firmwareVersion", label: "Firmware version", type: "text" },
        ]} />
    </section>
  );
}

export function RemoveInstallation({ tenantId, rows }: { tenantId: string; rows: DeviceInstallation[] }) {
  const client = useQueryClient();
  const active = rows.find((row) => row.installationStatus === "ACTIVE");
  const [open, setOpen] = useState(false);
  const remove = useMutation({
    mutationFn: () => removeDeviceInstallation(tenantId, active!.id, "Removed from device detail"),
    onSuccess: () => {
      setOpen(false);
      return client.invalidateQueries({ queryKey: ["installations", tenantId] });
    },
  });
  if (!active) return null;
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Remove meter</h2>
      <p className="text-sm text-slate-600">End the active installation on this device so it can be replaced.</p>
      <ErrorAlert message={remove.error?.message} />
      <SuccessBanner message={remove.isSuccess ? "Installation removed." : null} />
      <button className="control" onClick={() => { remove.reset(); setOpen(true); }}>Remove active installation</button>
      {open && (
        <ConfirmationDialog open title="Remove installation?" confirmLabel="Remove installation"
          description="This records a meter removal. The device stays in the registry."
          busy={remove.isPending} error={remove.error?.message}
          onCancel={() => setOpen(false)} onConfirm={() => remove.mutate()} />
      )}
    </section>
  );
}