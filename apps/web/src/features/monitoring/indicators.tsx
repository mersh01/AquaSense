"use client";

import { ChartContainer, ErrorAlert, LoadingState, StatisticsCard } from "@/components/shared";
import { getOperationalIndicators, type MetricDefinition, type OperationalIndicators } from "@/lib/api/reports";
import { formatDateTime, formatNumber } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { BellRing, Gauge, RefreshCw, Users, Waves } from "lucide-react";
import type { ReactNode } from "react";

export function Refresh({ busy, onClick }: { busy: boolean; onClick: () => void }) {
  return (
    <button className="control" disabled={busy} onClick={onClick}>
      <RefreshCw size={15} className={busy ? "animate-spin" : ""} />Refresh
    </button>
  );
}

export function Definitions({ metrics }: { metrics?: MetricDefinition[] }) {
  if (!metrics?.length) return null;
  return (
    <details className="panel text-sm">
      <summary className="cursor-pointer font-semibold">Metric definitions</summary>
      <dl className="mt-3 grid gap-3 sm:grid-cols-2">
        {metrics.map((m) => (
          <div key={m.code}>
            <dt className="font-medium">{m.label} · {m.unit}</dt>
            <dd className="mt-1 text-slate-600">{m.description}</dd>
          </div>
        ))}
      </dl>
    </details>
  );
}

function BillingSnapshot({ data }: { data: OperationalIndicators }) {
  const amounts = [
    ["Total billed", data.totalBilledAmount],
    ["Payments received", data.totalPaidAmount],
    ["Outstanding", data.outstandingBilledAmount],
  ] as const;
  return (
    <section className="panel">
      <h2 className="font-semibold">Billing &amp; collections</h2>
      <p className="mt-1 text-xs text-slate-500">
        {formatNumber(data.issuedInvoiceCount, 0)} issued invoices · {data.billedConsumption} {data.consumptionUnit} billed
      </p>
      <dl className="mt-3 divide-y divide-slate-100 text-sm">
        {amounts.map(([label, amount]) => (
          <div key={label} className="flex flex-wrap justify-between gap-2 py-3">
            <dt className="text-slate-600">{label}</dt>
            <dd className="break-all font-semibold tabular-nums">{amount} {data.currencyCode}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

export function Indicators({ tenantId, unitId, detail = false, side }: {
  tenantId: string;
  unitId?: string;
  detail?: boolean;
  side?: ReactNode;
}) {
  const query = useQuery({
    queryKey: ["dashboard-indicators", tenantId, unitId ?? null],
    queryFn: ({ signal }) => getOperationalIndicators(tenantId, unitId, signal),
    retry: false,
  });
  if (query.isError) return <ErrorAlert message="Could not load indicators for this selection." onRetry={() => void query.refetch()} />;
  if (!query.data) return <LoadingState label="Loading indicators…" />;
  const data = query.data;
  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-xs text-slate-600">
          {data.coverageDescription} · Updated <time dateTime={data.computedAt}>{formatDateTime(data.computedAt)}</time>
        </p>
        <Refresh busy={query.isFetching} onClick={() => void query.refetch()} />
      </div>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        <StatisticsCard label="Customers" value={formatNumber(data.totalCustomers, 0)} icon={<Users size={18} />} tone="sky" />
        <StatisticsCard label="Active connections" value={formatNumber(data.activeConnections, 0)}
          subtitle={`of ${formatNumber(data.totalConnections, 0)} connections`} icon={<Waves size={18} />} tone="emerald" />
        <StatisticsCard label="Installed meters" value={formatNumber(data.installedMeters, 0)}
          subtitle={`of ${formatNumber(data.totalMeters, 0)} meters`} icon={<Gauge size={18} />} />
        <StatisticsCard label="Open alerts" value={formatNumber(data.openAlertCount, 0)}
          icon={<BellRing size={18} />} tone={data.openAlertCount ? "rose" : "emerald"} />
      </div>
      <div className="grid gap-4 xl:grid-cols-2">
        <BillingSnapshot data={data} />
        {side ?? (
          <ChartContainer className="panel" title="Network coverage" subtitle="Connections and meters in this scope">
            <div className="space-y-6">
              {[
                { name: "Active connections", value: data.activeConnections, total: data.totalConnections },
                { name: "Installed meters", value: data.installedMeters, total: data.totalMeters },
              ].map(({ name, value, total }) => (
                <label key={name} className="block text-sm">
                  <span className="mb-2 flex justify-between gap-2">{name}<span>{formatNumber(value)} / {formatNumber(total)}</span></span>
                  {total > 0 ? <progress className="h-3 w-full accent-sky-600" value={value} max={total} />
                    : <span className="text-xs text-slate-500">No records in scope</span>}
                </label>
              ))}
            </div>
          </ChartContainer>
        )}
      </div>
      {detail && <Definitions metrics={data.metricDefinitions} />}
    </div>
  );
}
