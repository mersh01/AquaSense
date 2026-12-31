"use client";

import { ConfirmationDialog, DataTable, DynamicForm, ErrorAlert, SearchableSelect, StatusBadge, SuccessBanner } from "@/components/shared";
import type { Device } from "@/lib/api/devices";
import { discardIngestionFailure, listIngestionFailures, replayIngestionFailure, type IngestionFailure } from "@/lib/api/telemetry";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery } from "@tanstack/react-query";
import { memo, useState } from "react";
import { z } from "zod";
import { readingSchema, readingUnits, useRefreshReadings } from "./reading-input";

const replaySchema = readingSchema.extend({
  measuredAt: z.string().refine((text) => Number.isFinite(Date.parse(`${text}Z`)), "Enter the UTC measurement time"),
});

function replayMessageId(row: IngestionFailure) {
  return `${row.messageId ?? row.id}-replay`;
}

function replayDefaults(row: IngestionFailure) {
  const payload = row.quarantinePayload ?? {};
  const unit = readingSchema.shape.readingUnit.safeParse(payload.readingUnit);
  const instant = new Date(typeof payload.measuredAt === "string" ? payload.measuredAt : row.receivedAt);
  return {
    readingValue: typeof payload.readingValue === "number" && payload.readingValue >= 0 ? payload.readingValue : undefined,
    readingUnit: unit.success ? unit.data : undefined,
    measuredAt: Number.isFinite(instant.getTime()) ? instant.toISOString().slice(0, -1) : "",
  };
}

export const Quarantine = memo(function Quarantine({ tenantId, device, canReplay }: {
  tenantId: string; device: Device; canReplay: boolean;
}) {
  const [page, setPage] = useState(0);
  const [pending, setPending] = useState<{ row: IngestionFailure; action: "replay" | "discard" } | null>(null);
  const [selectedFailureId, setSelectedFailureId] = useState<string | null>(null);
  const refresh = useRefreshReadings(tenantId, device.id);
  const failures = useQuery({
    queryKey: ["telemetry", tenantId, device.id, "failures", page],
    queryFn: () => listIngestionFailures(tenantId, device.id, page),
  });
  const change = useMutation({
    mutationFn: async ({ id, input }: { id: string; input?: z.infer<typeof replaySchema> }) => {
      if (!input) {
        await discardIngestionFailure(tenantId, id);
        return "Quarantined message discarded.";
      }
      const selected = (failures.data?.content ?? []).find((row) => row.id === id) ?? pending?.row;
      const result = await replayIngestionFailure(tenantId, id, {
        ...input,
        messageId: selected ? replayMessageId(selected) : `${id}-replay`,
        externalDeviceId: device.externalDeviceId,
        measuredAt: new Date(`${input.measuredAt}Z`).toISOString(),
      });
      return result.duplicate ? "Replay matched an existing reading." : "Corrected message replayed.";
    },
    onSuccess: () => { setPending(null); return refresh(); },
  });
  return (
    <section className="space-y-3">
      <h2 className="font-semibold">Recent ingestion failures</h2>
      <ErrorAlert message={failures.error?.message} onRetry={() => void failures.refetch()} />
      <SuccessBanner message={change.data} />
      {!failures.isError && <DataTable<IngestionFailure> data={failures.data?.content ?? []} loading={failures.isLoading}
        searchable={false} emptyMessage="No rejected ingest attempts recorded."
        serverPage={{ index: page, count: failures.data?.totalPages ?? 0, total: failures.data?.totalElements ?? 0, onChange: setPage }}
        columns={[
          { accessorKey: "receivedAt", header: "Received", cell: ({ row }) => formatDateTime(row.original.receivedAt) },
          { accessorKey: "failureCode", header: "Code" },
          { accessorKey: "failureDetail", header: "Detail" },
          { accessorKey: "replayStatus", header: "Replay", cell: ({ row }) => <StatusBadge status={row.original.replayStatus ?? "UNKNOWN"} /> },
          { id: "actions", header: "Actions", cell: ({ row: { original: row } }) =>
            canReplay && row.replayStatus === "QUARANTINED" && row.deviceId === device.id ? (
              <div className="flex flex-wrap gap-3">
                <button disabled={change.isPending} className="text-sky-800 hover:underline"
                  onClick={() => { change.reset(); setSelectedFailureId(row.id); setPending({ row, action: "replay" }); }}>Correct &amp; replay</button>
                <button disabled={change.isPending} className="text-rose-800 hover:underline"
                  onClick={() => { change.reset(); setPending({ row, action: "discard" }); }}>Discard</button>
              </div>
            ) : "—" },
        ]} />}
      {canReplay && pending?.action === "discard" && <ConfirmationDialog open destructive title="Discard quarantined message?"
        description={`${pending.row.messageId ?? pending.row.id} will no longer be available for replay.`}
        confirmLabel="Discard message" error={change.error?.message} busy={change.isPending}
        onCancel={() => setPending(null)} onConfirm={() => change.mutate({ id: pending.row.id })} />}
      {canReplay && pending?.action === "replay" && (() => {
        const quarantined = (failures.data?.content ?? []).filter((row) => row.replayStatus === "QUARANTINED" && row.deviceId === device.id);
        const selected = quarantined.find((row) => row.id === selectedFailureId) ?? pending.row;
        return <div className="panel space-y-3">
        <h3 className="font-medium">Replay quarantined message</h3>
        <label className="block text-sm">
          Quarantined message
          <SearchableSelect
            id="quarantined-message"
            options={quarantined.map((row) => ({
              value: row.id,
              label: row.messageId ?? row.id,
              description: row.failureCode,
            }))}
            value={selected.id}
            onChange={(value) => {
              const next = quarantined.find((row) => row.id === value);
              if (!next) return;
              setSelectedFailureId(next.id);
              setPending({ row: next, action: "replay" });
            }}
            placeholder="Select a quarantined message"
            searchPlaceholder="Search messages"
            allowClear={false}
          />
        </label>
        <ErrorAlert message={change.error?.message} />
        <DynamicForm<z.infer<typeof replaySchema>> key={selected.id} schema={replaySchema} defaultValues={replayDefaults(selected)}
          busy={change.isPending} submitLabel="Submit replay" onSubmit={(input) => change.mutate({ id: selected.id, input })}
          fields={[
            { name: "readingValue", label: "Corrected reading value", type: "number", min: 0, step: "any" },
            { name: "readingUnit", label: "Corrected unit", type: "select", options: readingUnits },
            { name: "measuredAt", label: "Measured at (UTC)", type: "datetime", step: "0.001" },
          ]} />
        <button type="button" className="text-sm text-sky-800 hover:underline" disabled={change.isPending} onClick={() => { setPending(null); setSelectedFailureId(null); }}>Cancel</button>
      </div>;
      })()}
    </section>
  );
});
