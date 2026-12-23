"use client";

import { DynamicForm, ErrorAlert, SuccessBanner } from "@/components/shared";
import { getConnectionAssignmentsAt, updateConnectionDetails, type ServiceConnection } from "@/lib/api/connections";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const addressSchema = z.object({
  serviceAddress: z.string().trim().max(2000),
  notes: z.string().trim().max(2000),
});

export function ConnectionAddressForm({ tenantId, connection }: { tenantId: string; connection: ServiceConnection }) {
  const client = useQueryClient();
  const save = useMutation({
    mutationFn: (input: z.infer<typeof addressSchema>) => updateConnectionDetails(tenantId, connection.id, {
      serviceAddress: input.serviceAddress || undefined, notes: input.notes || undefined,
    }),
    onSuccess: () => client.invalidateQueries({ queryKey: ["connections", tenantId] }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Service address</h2>
      <SuccessBanner message={save.isSuccess ? "Connection updated." : null} />
      <ErrorAlert message={save.error?.message} />
      <DynamicForm key={connection.serviceAddress ?? ""} schema={addressSchema}
        defaultValues={{ serviceAddress: connection.serviceAddress ?? "", notes: "" }}
        busy={save.isPending} submitLabel="Save address" onSubmit={(values) => save.mutate(values)}
        fields={[
          { name: "serviceAddress", label: "Service address", type: "text", colSpan: 2 },
          { name: "notes", label: "Notes (optional)", type: "text", colSpan: 2 },
        ]} />
    </section>
  );
}

export function AssignmentSnapshot({ tenantId, connectionId }: { tenantId: string; connectionId: string }) {
  const [when, setWhen] = useState("");
  const [snapshot, setSnapshot] = useState<Record<string, unknown> | null>(null);
  const load = useMutation({
    mutationFn: () => getConnectionAssignmentsAt(tenantId, connectionId, new Date(when).toISOString()),
    onSuccess: setSnapshot,
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Assignment at a date</h2>
      <p className="text-sm text-slate-600">Look up the organization unit and service area that applied at a past time.</p>
      <ErrorAlert message={load.error?.message} />
      <label className="block max-w-sm space-y-1 text-sm">Effective time
        <input className="control w-full" type="datetime-local" value={when} onChange={(event) => setWhen(event.target.value)} />
      </label>
      <button className="control" disabled={!when || load.isPending} onClick={() => load.mutate()}>Load snapshot</button>
      {snapshot && (
        <pre className="overflow-auto rounded-md bg-slate-50 p-3 text-xs">{JSON.stringify(snapshot, null, 2)}</pre>
      )}
    </section>
  );
}