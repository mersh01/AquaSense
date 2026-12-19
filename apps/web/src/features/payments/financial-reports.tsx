"use client";

import { ChartContainer, DataTable, ErrorAlert, LoadingState, OrganizationSelector, StatisticsCard } from "@/components/shared";
import { cents } from "@/features/billing/decimal";
import { serverPage } from "@/features/billing/financial-action";
import { listOrganizationUnits } from "@/lib/api/organization";
import {
  downloadLedgerExport, getCollectionSummary, getLedgerReconciliation, getOrganizationAgingBreakdown,
  getReceivablesAging, listLedgerEntries, type LedgerEntry, type ReceivablesAging,
} from "@/lib/api/payments";
import { useMutation, useQuery } from "@tanstack/react-query";
import { useState } from "react";

export function Receivables({ tenantId, canListUnits }: { tenantId: string; canListUnits: boolean }) {
  const [unitId, setUnitId] = useState<string | null>(null);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: canListUnits,
    retry: false,
  });
  const organizationUnitId = canListUnits && unitId ? unitId : undefined;
  const aging = useQuery({
    queryKey: ["finance", tenantId, "aging", organizationUnitId],
    queryFn: () => getReceivablesAging(tenantId, { organizationUnitId }),
  });
  const breakdown = useQuery({
    queryKey: ["finance", tenantId, "breakdown", organizationUnitId],
    queryFn: () => getOrganizationAgingBreakdown(tenantId, organizationUnitId!),
    enabled: Boolean(organizationUnitId),
  });
  const collections = useQuery({
    queryKey: ["finance", tenantId, "collections", organizationUnitId],
    queryFn: () => getCollectionSummary(tenantId, { organizationUnitId }),
  });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Collections and receivables</h2>
      {canListUnits && <label className="block max-w-md space-y-1 text-sm">
        <span>Organization scope</span>
        <OrganizationSelector units={units.data ?? []} value={unitId} onChange={setUnitId}
          disabled={units.isLoading} emptyLabel="All accessible units" />
      </label>}
      {canListUnits && <ErrorAlert message={units.error?.message} onRetry={() => void units.refetch()} />}
      {(collections.isLoading || aging.isLoading) && <LoadingState label="Loading receivables…" />}
      <ErrorAlert message={collections.error?.message} onRetry={() => void collections.refetch()} />
      <ErrorAlert message={aging.error?.message} onRetry={() => void aging.refetch()} />
      <div className="grid gap-3 md:grid-cols-2">
        {collections.data && !collections.error && <StatisticsCard label="Collections"
          value={`${collections.data.totalCollected} ${collections.data.currencyCode}`}
          subtitle={`${collections.data.paymentCount} verified payments · ${collections.data.fromDate} – ${collections.data.toDate}`} />}
        {aging.data && !aging.error && <StatisticsCard label="Outstanding"
          value={`${aging.data.totalOutstanding} ${aging.data.currencyCode}`}
          subtitle={`${aging.data.openInvoiceCount} open invoices · As of ${aging.data.asOfDate}`} />}
      </div>
      {aging.data && !aging.error && <AgingChart report={aging.data} />}
      {organizationUnitId && <>
        <h3 className="text-sm font-semibold">Aging by child organization</h3>
        <ErrorAlert message={breakdown.error?.message} onRetry={() => void breakdown.refetch()} />
        {!breakdown.error && <DataTable data={breakdown.data?.rows ?? []} loading={breakdown.isLoading} searchable={false}
          emptyMessage="No child units found." columns={[
            { accessorKey: "organizationUnitId", header: "Organization", cell: ({ row }) =>
              units.data?.find((unit) => unit.id === row.original.organizationUnitId)?.name ?? row.original.organizationUnitId },
            { id: "amount", header: "Outstanding", cell: ({ row }) => `${row.original.aging.totalOutstanding} ${row.original.aging.currencyCode}` },
            { id: "count", header: "Open invoices", cell: ({ row }) => row.original.aging.openInvoiceCount },
          ]} />}
      </>}
    </section>
  );
}

function AgingChart({ report }: { report: ReceivablesAging }) {
  const { buckets } = report;
  const rows = [
    ["Current", buckets.current], ["1–30 days", buckets.days1To30], ["31–60 days", buckets.days31To60],
    ["61–90 days", buckets.days61To90], ["Over 90 days", buckets.daysOver90],
  ];
  const total = cents(report.totalOutstanding);
  return (
    <ChartContainer title="Receivables aging" subtitle="Share of total outstanding by due date">
      <dl className="space-y-3 text-sm">
        {rows.map(([label, amount]) => (
          <div key={label} className="grid grid-cols-2 gap-1">
            <dt>{label}</dt>
            <dd className="break-all text-right tabular-nums">{amount} {report.currencyCode}</dd>
            <dd aria-hidden className="col-span-2 h-2 overflow-hidden rounded-full bg-slate-100">
              <div className="h-full rounded-full bg-sky-700"
                style={{ width: total > 0 ? `${cents(amount) * BigInt(100) / total}%` : "0%" }} />
            </dd>
          </div>
        ))}
      </dl>
    </ChartContainer>
  );
}

export function Ledger({ tenantId }: { tenantId: string }) {
  const [page, setPage] = useState(0);
  const entries = useQuery({
    queryKey: ["finance", tenantId, "ledger", page],
    queryFn: () => listLedgerEntries(tenantId, { page }),
  });
  const reconciliation = useQuery({
    queryKey: ["finance", tenantId, "ledger-reconciliation"],
    queryFn: () => getLedgerReconciliation(tenantId),
  });
  const download = useMutation({ mutationFn: () => downloadLedgerExport(tenantId) });
  const result = reconciliation.data;
  return (
    <section className="panel space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">Ledger reconciliation · tenant</h2>
        <button className="control" disabled={download.isPending} onClick={() => download.mutate()}>
          Download ledger CSV (up to 5,000 rows)
        </button>
      </div>
      <ErrorAlert message={download.error?.message} />
      <ErrorAlert message={reconciliation.error?.message} onRetry={() => void reconciliation.refetch()} />
      {reconciliation.isLoading && <LoadingState label="Reconciling ledger…" />}
      {result && !reconciliation.error && <div className="grid gap-3 md:grid-cols-3">
        <StatisticsCard label="Net receivable" value={`${result.ledgerNetReceivable} ${result.currencyCode}`} subtitle={`As of ${result.asOfDate}`} />
        <StatisticsCard label="Aging outstanding" value={`${result.agingOutstanding} ${result.currencyCode}`} />
        <StatisticsCard label="Difference" value={`${result.difference} ${result.currencyCode}`} />
      </div>}
      {entries.error ? <ErrorAlert message={entries.error.message} onRetry={() => void entries.refetch()} /> :
        <DataTable<LedgerEntry> data={entries.data?.content ?? []} loading={entries.isLoading}
          serverPage={serverPage(entries.data, setPage)} searchable={false} emptyMessage="No ledger entries." columns={[
            { accessorKey: "effectiveAt", header: "Effective" },
            { accessorKey: "entryType", header: "Entry type" },
            { accessorKey: "referenceCode", header: "Reference" },
            { accessorKey: "signedAmount", header: "Signed amount", cell: ({ row }) => `${row.original.signedAmount} ${row.original.currencyCode}` },
          ]} />}
    </section>
  );
}
