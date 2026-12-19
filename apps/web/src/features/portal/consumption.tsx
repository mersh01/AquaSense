import { DateRangePicker, EmptyState, ErrorAlert, LoadingState, StatisticsCard } from "@/components/shared";
import { getPortalConsumption } from "@/lib/api/portal";
import { useQuery } from "@tanstack/react-query";
import { Droplets, Gauge, ListChecks } from "lucide-react";
import { useState } from "react";

const defaultRange = { from: "", to: "" };

export function Consumption({ tenantId, connectionId }: { tenantId: string; connectionId: string }) {
  const [range, setRange] = useState(defaultRange);
  const custom = Boolean(range.from || range.to);
  const valid = !custom || Boolean(range.from && range.to && range.from <= range.to);
  // The API defaults to the last 30 days and includes both measurement bounds.
  const from = range.from ? `${range.from}T00:00:00Z` : undefined;
  const to = range.to ? `${range.to}T23:59:59.999999Z` : undefined;
  const consumption = useQuery({
    queryKey: ["portal", tenantId, "consumption", connectionId, from, to],
    queryFn: () => getPortalConsumption(tenantId, connectionId, from, to),
    enabled: valid,
    retry: false,
    gcTime: 0,
  });
  const data = consumption.data;

  return (
    <section className="space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">Validated consumption</h2>
          <p className="text-sm text-slate-600">{custom ? "Selected dates are inclusive (UTC)." : "Last 30 days"}</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <DateRangePicker value={range} onChange={setRange} presets={false} />
          {custom && <button type="button" className="control" onClick={() => setRange(defaultRange)}>Last 30 days</button>}
        </div>
      </div>
      {!valid ? (
        <p className="text-sm text-slate-600">Choose both dates, with the end date on or after the start date.</p>
      ) : consumption.isError ? (
        <ErrorAlert message="Unable to load consumption." onRetry={() => void consumption.refetch()} />
      ) : !data ? (
        <LoadingState label="Loading consumption…" />
      ) : !data.hasActiveMeter ? (
        <EmptyState title="No active meter on this connection" />
      ) : (
        <>
          <div className="grid gap-3 sm:grid-cols-3">
            <StatisticsCard label="Billable consumption" value={`${data.billableConsumption} ${data.unit ?? ""}`} icon={<Droplets />} tone="sky" />
            <StatisticsCard label="Validated intervals" value={data.billableIntervalCount} icon={<ListChecks />} tone="emerald"
              subtitle={`Anomalous intervals excluded: ${data.anomalyIntervalCount}`} />
            <StatisticsCard label="Meter ID" value={data.externalDeviceId ?? "—"} icon={<Gauge />} />
          </div>
          {data.anomalyIntervalCount > 0 && (
            <p className="text-sm text-amber-800">
              Excluded from the total: {data.excludedAnomalyVolume} {data.unit}
            </p>
          )}
        </>
      )}
    </section>
  );
}
