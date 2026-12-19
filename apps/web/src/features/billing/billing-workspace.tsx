"use client";

import { DataTable, DynamicForm, EmptyState, ErrorAlert, LoadingState, StatusBadge } from "@/components/shared";
import {
  closeBillingPeriod, createBillingPeriod, listBillingPeriods, listInvoices, listTariffPlans,
  type BillingPeriod, type InvoiceSummary,
} from "@/lib/api/billing";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useInfiniteQuery, useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";
import { serverPage, useFinancialAction } from "./financial-action";
import { Issuance } from "./issuance";
import { TariffPlans } from "./tariff-plans";

function nextPage({ page, totalPages }: { page: number; totalPages: number }) {
  return page + 1 < totalPages ? page + 1 : undefined;
}

export function BillingWorkspace({ tenantId }: { tenantId: string }) {
  const { can, canAny } = useTenantPermissions(tenantId);
  const [selected, setSelected] = useState("");
  const periods = useInfiniteQuery({
    queryKey: ["finance", tenantId, "periods"],
    queryFn: ({ pageParam }) => listBillingPeriods(tenantId, pageParam),
    enabled: can(Permission.billingPeriodRead),
    initialPageParam: 0, getNextPageParam: nextPage,
  });
  const tariffs = useInfiniteQuery({
    queryKey: ["finance", tenantId, "tariffs"],
    queryFn: ({ pageParam }) => listTariffPlans(tenantId, pageParam),
    enabled: can(Permission.tariffRead),
    initialPageParam: 0, getNextPageParam: nextPage,
  });
  const options = can(Permission.billingPeriodRead) ? periods.data?.pages.flatMap((p) => p.content) ?? [] : [];
  const plans = can(Permission.tariffRead) ? tariffs.data?.pages.flatMap((p) => p.content) ?? [] : [];
  const period = options.find((p) => p.id === selected) ?? options.find((p) => p.status === "OPEN") ?? options[0];
  const canIssue = can(Permission.billingInvoiceIssue);
  const canPreview = can(Permission.billingPreviewRead);
  const canRead = can(Permission.billingInvoiceRead);
  if (!canAny(Permission.billingInvoiceRead, Permission.billingPeriodRead, Permission.billingPeriodManage,
    Permission.tariffRead, Permission.tariffManage)) {
    return <EmptyState title="Billing access unavailable" description="Period access is needed to select a billing period." />;
  }
  return (
    <>
      {can(Permission.billingPeriodRead) && (
        <section className="panel space-y-3">
          <div className="flex flex-wrap items-end gap-3">
            <label className="min-w-0 flex-1 space-y-1 text-sm font-medium">
              <span>Billing period</span>
              <select className="control w-full" value={period?.id ?? ""} disabled={!period}
                onChange={(event) => setSelected(event.target.value)}>
                {!period && <option>{periods.isLoading ? "Loading periods…" : "No period selected"}</option>}
                {options.map((p) => <option key={p.id} value={p.id}>
                  {p.name} · {p.startDate} – {p.endDate} ({p.status})
                </option>)}
              </select>
            </label>
            {periods.hasNextPage && <button className="control" disabled={periods.isFetching}
              onClick={() => void periods.fetchNextPage()}>Load older periods</button>}
            {period && <StatusBadge status={period.status} />}
          </div>
          <ErrorAlert message={periods.error?.message} onRetry={() => void periods.refetch()} />
        </section>
      )}
      {can(Permission.billingPeriodManage) && <PeriodActions key={`period-${period?.id}`} tenantId={tenantId} period={period} />}
      {canRead && (!can(Permission.billingPeriodRead) || period) && (
        <InvoiceList key={`invoices-${period?.id}`} tenantId={tenantId} periodId={period?.id} />
      )}
      {period && (canPreview || (canIssue && period.status === "OPEN")) && (
        <Issuance key={`issuance-${period.id}`} tenantId={tenantId} period={period} plans={plans}
          canIssue={canIssue && period.status === "OPEN"} canPreview={canPreview} canRead={canRead}
          canReadTariffs={can(Permission.tariffRead)} canReadConnections={can(Permission.connectionRead)} />
      )}
      {can(Permission.tariffRead) && <ErrorAlert message={tariffs.error?.message} onRetry={() => void tariffs.refetch()} />}
      {canAny(Permission.tariffRead, Permission.tariffManage) && (
        <TariffPlans tenantId={tenantId} plans={plans} loading={tariffs.isLoading}
          canRead={can(Permission.tariffRead)} canManage={can(Permission.tariffManage)}
          more={tariffs.hasNextPage && <button className="control" disabled={tariffs.isFetching}
            onClick={() => void tariffs.fetchNextPage()}>Load more tariffs</button>} />
      )}
    </>
  );
}

const periodSchema = z.object({
  name: z.string().trim().min(1).max(100),
  startDate: z.iso.date(),
  endDate: z.iso.date(),
}).refine((p) => p.endDate >= p.startDate, { path: ["endDate"], message: "End date cannot precede start date." });

function PeriodActions({ tenantId, period }: { tenantId: string; period?: BillingPeriod }) {
  const action = useFinancialAction(tenantId);
  return (
    <section className="panel space-y-3">
      {action.feedback}
      <details>
        <summary className="cursor-pointer text-sm font-medium">Create billing period</summary>
        <DynamicForm key={action.revision} className="mt-3" schema={periodSchema} fields={[
          { name: "name", label: "Period name", type: "text", colSpan: 2 },
          { name: "startDate", label: "Start date", type: "date" },
          { name: "endDate", label: "End date", type: "date" },
        ]} submitLabel="Create period" busy={action.busy} onSubmit={(values) => action.confirm({
          title: "Create billing period?", description: `${values.name}: ${values.startDate} – ${values.endDate}.`,
          execute: async () => `Created period ${(await createBillingPeriod(tenantId, values)).name}.`,
        })} />
      </details>
      {period?.status === "OPEN" && <button className="control text-rose-700" onClick={() => action.confirm({
        title: "Close billing period?", destructive: true,
        description: `Closing ${period.name} prevents further invoice issuance for this period.`,
        execute: async () => `Closed period ${(await closeBillingPeriod(tenantId, period.id)).name}.`,
      })}>Close selected period</button>}
    </section>
  );
}

function InvoiceList({ tenantId, periodId }: { tenantId: string; periodId?: string }) {
  const [page, setPage] = useState(0);
  const invoices = useQuery({
    queryKey: ["finance", tenantId, "invoices", periodId, page],
    queryFn: () => listInvoices(tenantId, { billingPeriodId: periodId, page }),
  });
  if (invoices.isLoading) return <LoadingState label="Loading invoices…" />;
  if (invoices.error) return <ErrorAlert message={invoices.error.message} onRetry={() => void invoices.refetch()} />;
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">{periodId ? "Invoices" : "Invoices · all periods"}</h2>
      <DataTable<InvoiceSummary> data={invoices.data?.content ?? []} searchable={false}
        serverPage={serverPage(invoices.data, setPage)} emptyMessage="No invoices found." columns={[
          { accessorKey: "invoiceNumber", header: "Number", cell: ({ row }) =>
            <Link className="font-medium text-sky-800 hover:underline" href={`/admin/billing/invoices/${row.original.id}`}>{row.original.invoiceNumber}</Link> },
          { accessorKey: "issueDate", header: "Issued" },
          { accessorKey: "dueDate", header: "Due" },
          { accessorKey: "totalAmount", header: "Total", cell: ({ row }) => `${row.original.totalAmount} ${row.original.currencyCode}` },
          { accessorKey: "balanceDue", header: "Balance due", cell: ({ row }) => `${row.original.balanceDue} ${row.original.currencyCode}` },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        ]} />
    </section>
  );
}
