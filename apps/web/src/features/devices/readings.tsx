"use client";

import { DataTable, DetailDrawer, DynamicForm, ErrorAlert, LoadingState, StatisticsCard, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  correctMeterReading, evaluateConsumptionAnomalies, getIngestionSummary, listMeterReadings,
  listReadingCorrections, type MeterReading,
} from "@/lib/api/telemetry";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const correctionSchema = z.object({
  correctedValue: z.string().trim().min(1, "Enter the corrected value"),
  reason: z.string().trim().min(1, "Enter a reason").max(2000),
});

export function Readings({ tenantId, deviceId, canCorrect = false }: {
  tenantId: string; deviceId: string; canCorrect?: boolean;
}) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<MeterReading | null>(null);
  const health = useQuery({
    queryKey: ["telemetry", tenantId, deviceId, "health"],
    queryFn: () => getIngestionSummary(tenantId, deviceId),
  });
  const readings = useQuery({
    queryKey: ["telemetry", tenantId, deviceId, "readings", page],
    queryFn: () => listMeterReadings(tenantId, { deviceId }, page),
  });
  const summary = health.data;
  const corrections = useQuery({
    queryKey: ["telemetry", tenantId, selected?.id, "corrections"],
    queryFn: () => listReadingCorrections(tenantId, selected!.id),
    enabled: Boolean(selected),
  });
  const correct = useMutation({
    mutationFn: (values: z.infer<typeof correctionSchema>) => correctMeterReading(tenantId, selected!.id, {
      correctedValue: values.correctedValue, correctedUnit: selected!.readingUnit, reason: values.reason,
    }),
    onSuccess: () => {
      setSelected(null);
      return client.invalidateQueries({ queryKey: ["telemetry", tenantId, deviceId] });
    },
  });
  const anomalies = useMutation({
    mutationFn: () => evaluateConsumptionAnomalies(tenantId, deviceId),
    onSuccess: () => client.invalidateQueries({ queryKey: ["alerts", tenantId] }),
  });
  return (
    <>
      <section className="space-y-3">
        <h2 className="font-semibold">Ingestion health</h2>
        <ErrorAlert message={health.error?.message} onRetry={() => void health.refetch()} />
        {health.isLoading && <LoadingState />}
        <ErrorAlert message={anomalies.error?.message} />
        <SuccessBanner message={anomalies.isSuccess ? "Anomaly check finished. Review alerts for leak or high-consumption findings." : null} />
        <button className="control" disabled={anomalies.isPending} onClick={() => anomalies.mutate()}>
          Run leak and high-consumption check
        </button>
        {summary && <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
          <StatisticsCard label="Communication" value={summary.communicationStatus ?? "—"}
            subtitle={summary.offlineThresholdHours != null ? `Offline threshold: ${summary.offlineThresholdHours}h` : undefined} />
          <StatisticsCard label="Accepted readings" value={summary.acceptedReadingCount} />
          <StatisticsCard label="Failures (24h)" value={summary.failureCountLast24Hours} />
          <StatisticsCard label="Latest ingest lag" value={summary.latestIngestLagSeconds == null ? "—" : `${summary.latestIngestLagSeconds}s`}
            subtitle={`Last received: ${formatDateTime(summary.lastReadingReceivedAt)}`} />
        </div>}
      </section>
      <section className="space-y-3">
        <h2 className="font-semibold">Recent readings</h2>
        <ErrorAlert message={readings.error?.message} onRetry={() => void readings.refetch()} />
        {!readings.isError && <DataTable<MeterReading> data={readings.data?.content ?? []} loading={readings.isLoading}
          searchable={false} emptyMessage="No readings ingested yet."
          serverPage={{ index: page, count: readings.data?.totalPages ?? 0, total: readings.data?.totalElements ?? 0, onChange: setPage }}
          columns={[
            { accessorKey: "measuredAt", header: "Measured", cell: ({ row }) => formatDateTime(row.original.measuredAt) },
            { accessorKey: "readingValue", header: "Value", cell: ({ row }) => `${row.original.readingValue} ${row.original.readingUnit}` },
            { accessorKey: "ingestionChannel", header: "Channel", cell: ({ row }) => row.original.ingestionChannel ?? "—" },
            { accessorKey: "validationStatus", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.validationStatus} /> },
            ...(canCorrect ? [{
              id: "correct", header: "", cell: ({ row }: { row: { original: MeterReading } }) => (
                <button className="text-sky-800 hover:underline" onClick={() => { correct.reset(); setSelected(row.original); }}>Correct</button>
              ),
            }] : []),
          ]} />}
      </section>
      {selected && (
        <DetailDrawer open title="Correct reading" subtitle={formatDateTime(selected.measuredAt)}
          onClose={() => { if (!correct.isPending) setSelected(null); }}>
          <p className="mb-3 text-sm">Current value: {selected.readingValue} {selected.readingUnit}</p>
          <ErrorAlert message={corrections.error?.message} />
          {corrections.data?.length ? (
            <ul className="mb-3 space-y-1 text-xs text-slate-600">
              {corrections.data.map((row) => (
                <li key={row.id}>{row.originalValue} → {row.correctedValue}: {row.reason}</li>
              ))}
            </ul>
          ) : null}
          <DynamicForm schema={correctionSchema} busy={correct.isPending} error={correct.error?.message}
            submitLabel="Save correction" onSubmit={(values) => correct.mutate(values)} fields={[
              { name: "correctedValue", label: "Corrected value", type: "text" },
              { name: "reason", label: "Reason", type: "textarea" },
            ]} />
        </DetailDrawer>
      )}
    </>
  );
}
