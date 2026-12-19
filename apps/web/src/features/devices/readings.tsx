"use client";

import { DataTable, ErrorAlert, LoadingState, StatisticsCard, StatusBadge } from "@/components/shared";
import { getIngestionSummary, listMeterReadings, type MeterReading } from "@/lib/api/telemetry";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";

export function Readings({ tenantId, deviceId }: { tenantId: string; deviceId: string }) {
  const [page, setPage] = useState(0);
  const health = useQuery({
    queryKey: ["telemetry", tenantId, deviceId, "health"],
    queryFn: () => getIngestionSummary(tenantId, deviceId),
  });
  const readings = useQuery({
    queryKey: ["telemetry", tenantId, deviceId, "readings", page],
    queryFn: () => listMeterReadings(tenantId, { deviceId }, page),
  });
  const summary = health.data;
  return (
    <>
      <section className="space-y-3">
        <h2 className="font-semibold">Ingestion health</h2>
        <ErrorAlert message={health.error?.message} onRetry={() => void health.refetch()} />
        {health.isLoading && <LoadingState />}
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
          ]} />}
      </section>
    </>
  );
}
