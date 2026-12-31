"use client";

import { DataTable, ErrorAlert, LoadingState, SearchableSelect, StatusBadge } from "@/components/shared";
import {
  bulkIssueInvoices, createBulkIssuanceJob, fetchIssuanceExceptions, getBulkIssuanceJob,
  getChargePreview, issueInvoice, listBulkIssuanceJobResults,
  type BillingPeriod, type BulkIssueReport, type BulkIssuanceJob, type TariffPlanSummary,
} from "@/lib/api/billing";
import { listConnections } from "@/lib/api/connections";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useEffect, useState } from "react";
import { z } from "zod";
import { useFinancialAction } from "./financial-action";

type Props = {
  tenantId: string;
  period: BillingPeriod;
  plans: TariffPlanSummary[];
  canPreview: boolean;
  canIssue: boolean;
  canRead: boolean;
  canReadTariffs: boolean;
  canReadConnections: boolean;
};

function finished(status: string) {
  return status === "COMPLETED" || status === "FAILED";
}

export function Issuance({ tenantId, period, plans, canPreview, canIssue, canRead, canReadTariffs, canReadConnections }: Props) {
  const [connection, setConnection] = useState("");
  const [connectionSearch, setConnectionSearch] = useState("");
  const [connectionOption, setConnectionOption] = useState<{ value: string; label: string; description?: string } | null>(null);
  const [tariffId, setTariffId] = useState("");
  const [page, setPage] = useState(0);
  const [showPreview, setShowPreview] = useState(false);
  const [job, setJob] = useState<BulkIssuanceJob>();
  const [pollUntil, setPollUntil] = useState(0);
  const [issuedId, setIssuedId] = useState("");
  const [bulkReport, setBulkReport] = useState<BulkIssueReport>();
  const [resultPage, setResultPage] = useState(0);
  const action = useFinancialAction(tenantId);
  const client = useQueryClient();
  const activePlans = plans.filter((plan) => plan.status === "ACTIVE");
  const plan = activePlans.find((p) => p.id === tariffId);
  const tariffPlanId = canReadTariffs ? plan?.id ?? "" : tariffId.trim();
  const serviceConnectionId = connection.trim();
  const validTariff = z.guid().safeParse(tariffPlanId).success;
  const validInput = validTariff && z.guid().safeParse(serviceConnectionId).success;
  const scope = { billingPeriodId: period.id, tariffPlanId };
  const input = { ...scope, serviceConnectionId };
  const preview = useQuery({
    queryKey: ["finance", tenantId, "preview", input],
    queryFn: () => getChargePreview(tenantId, input),
    enabled: canPreview && showPreview && validInput,
    retry: false,
  });
  const exceptions = useQuery({
    queryKey: ["finance", tenantId, "exceptions", period.id, page],
    queryFn: () => fetchIssuanceExceptions(tenantId, period.id, page),
    enabled: canPreview && period.status === "OPEN",
  });
  const progress = useQuery({
    queryKey: ["billing-job", tenantId, job?.id],
    queryFn: () => getBulkIssuanceJob(tenantId, job!.id),
    enabled: canRead && Boolean(job && !finished(job.status)),
    refetchInterval: ({ state }) =>
      state.error || state.dataUpdatedAt >= pollUntil || finished(state.data?.status ?? "") ? false : 1500,
    retry: false,
  });
  useEffect(() => {
    if (progress.data && finished(progress.data.status)) {
      setJob(progress.data);
      void client.invalidateQueries({ queryKey: ["finance", tenantId] });
    }
  }, [client, progress.data, tenantId]);
  const connections = useQuery({
    queryKey: ["connections", tenantId, "issuance-picker", connectionSearch],
    queryFn: () => listConnections(tenantId, 0, 50, { status: "ACTIVE", q: connectionSearch }),
    enabled: canReadConnections,
  });
  const current = progress.data ?? job;
  const running = current && !finished(current.status);
  const jobResults = useQuery({
    queryKey: ["billing-job-results", tenantId, current?.id, resultPage],
    queryFn: () => listBulkIssuanceJobResults(tenantId, current!.id, resultPage),
    enabled: canRead && Boolean(current && finished(current.status)),
  });
  const description = `${period.name} · ${plan?.code ?? tariffPlanId}`;
  const connectionLabel = connectionOption?.label ?? serviceConnectionId;
  const setConnectionId = (id: string) => {
    setConnection(id);
    setConnectionOption(id ? (connections.data?.content ?? [])
      .filter((item) => item.id === id)
      .map((item) => ({
        value: item.id, label: item.connectionNumber, description: item.serviceAddress ?? item.status,
      }))[0] ?? connectionOption : null);
    setShowPreview(false);
    setIssuedId("");
  };
  const changeTariff = (id: string | null) => {
    setTariffId(id ?? "");
    setShowPreview(false);
    setIssuedId("");
  };
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">{canIssue ? "Invoice issuance" : "Charge preview"}</h2>
      {action.feedback}
      {canRead && issuedId && <Link className="text-sm text-sky-800 underline" href={`/admin/billing/invoices/${issuedId}`}>View issued invoice</Link>}
      <div className="grid gap-3 text-sm sm:grid-cols-2">
        <div className="space-y-1">
          {canReadTariffs ? <>
            <span>Tariff plan</span>
            <SearchableSelect value={tariffPlanId || null} placeholder="Select active tariff" onChange={changeTariff}
              options={activePlans.map((p) => ({ value: p.id, label: `${p.code} · ${p.name}`, description: p.customerClass ?? undefined }))} />
          </> : <p className="text-slate-600">Tariff list access is required to choose a plan.</p>}
        </div>
        <div className="space-y-1">
          <span>Service connection</span>
          {canReadConnections ? (
            <SearchableSelect value={serviceConnectionId || null} placeholder="Select a connection"
              searchPlaceholder="Search connections"
              onSearch={setConnectionSearch} loading={connections.isFetching} error={connections.error?.message}
              selectedOption={connectionOption} emptyMessage="No connections match"
              options={(connections.data?.content ?? []).map((item) => ({
                value: item.id, label: item.connectionNumber, description: item.serviceAddress ?? item.status,
              }))}
              onChange={(id) => setConnectionId(id ?? "")} />
          ) : <p className="text-slate-600">Connection list access is required to issue a single invoice.</p>}
        </div>
      </div>
      <div className="flex flex-wrap gap-2">
        {canPreview && <button className="control" disabled={!validInput || preview.isFetching}
          onClick={() => showPreview ? void preview.refetch() : setShowPreview(true)}>Preview charge</button>}
        {canIssue && <button className="control" disabled={!validInput || action.busy || running} onClick={() => action.confirm({
          title: "Issue invoice?", description: `${description} · connection ${connectionLabel}.`,
          execute: async () => {
            const invoice = await issueInvoice(tenantId, input);
            setConnectionId("");
            setIssuedId(invoice.id);
            return `Issued invoice ${invoice.invoiceNumber}.`;
          },
        })}>Issue invoice</button>}
      </div>
      {canPreview && showPreview && validInput && <>
        {preview.isFetching && <LoadingState label="Calculating charge…" />}
        <ErrorAlert message={preview.error?.message} onRetry={() => void preview.refetch()} />
        {preview.data && !preview.isError && <div className="rounded-lg bg-sky-50 p-3 text-sm">
          <p>{preview.data.tariffName} · {preview.data.billableConsumption} {preview.data.consumptionUnit}</p>
          <p>Subtotal {preview.data.subtotal} · VAT ({preview.data.vatRatePercent}%) {preview.data.taxAmount} · <strong>Total {preview.data.totalAmount}</strong></p>
        </div>}
      </>}
      {canPreview && period.status === "OPEN" && <div className="space-y-2">
        <h3 className="text-sm font-semibold">Issuance exceptions · active connections</h3>
        <ErrorAlert message={exceptions.error?.message} onRetry={() => void exceptions.refetch()} />
        {!exceptions.isError && <DataTable data={exceptions.data?.exceptions ?? []} searchable={false}
          loading={exceptions.isLoading} emptyMessage="No issuance exceptions on this connection page."
          serverPage={exceptions.data && { index: page, count: exceptions.data.totalPages,
            total: exceptions.data.scannedConnections, onChange: setPage }}
          columns={[
            { accessorKey: "serviceConnectionId", header: "Connection", cell: ({ row }) => canReadConnections ?
              <Link className="text-sky-800 underline" href={`/admin/connections/${row.original.serviceConnectionId}`}>{row.original.connectionNumber ?? row.original.serviceConnectionId}</Link> :
              row.original.connectionNumber ?? row.original.serviceConnectionId },
            { accessorKey: "exceptionCodes", header: "Exceptions", cell: ({ row }) => row.original.exceptionCodes.join(", ") },
            { id: "select", header: "Action", cell: ({ row }) => <button className="control"
              onClick={() => setConnectionId(row.original.serviceConnectionId)}>Use connection</button> },
          ]} />}
      </div>}
      {canIssue && <div className="space-y-2 border-t pt-3 text-sm">
        <p>Bulk issuance uses the selected tariff for eligible connections, independent of the single connection above.</p>
        <div className="flex flex-wrap gap-2">
          <button className="control" disabled={!validTariff || running || action.busy} onClick={() => action.confirm({
            title: "Issue a page of invoices?", description: `${description} · up to 50 active connections on page ${page + 1}.`,
            execute: async () => {
              const report = await bulkIssueInvoices(tenantId, { ...scope, page, size: 50 });
              setBulkReport(report);
              setJob(undefined);
              return `Issued ${report.issuedCount}, skipped ${report.skippedCount}, failed ${report.failedCount}.`;
            },
          })}>Run bulk issue · page {page + 1}</button>
          {canRead && <button className="control" disabled={!validTariff || running || action.busy} onClick={() => action.confirm({
            title: "Start bulk issuance job?", description: `${description} · up to 500 active connections, starting at the first page.`,
            execute: async () => {
              const started = await createBulkIssuanceJob(tenantId, { ...scope, pageSize: 50, maxConnections: 500, asyncJob: true });
              setPollUntil(Date.now() + 120_000);
              setJob(started);
              return `Submitted job ${started.id}.`;
            },
          })}>Run full bulk job</button>}
        </div>
        {canRead && current && <p aria-live="polite"><StatusBadge status={current.status} /> Issued {current.issuedCount} · skipped {current.skippedCount} · failed {current.failedCount}</p>}
        {bulkReport?.results?.length ? <DataTable data={bulkReport.results} searchable={false} emptyMessage="No bulk results."
          columns={[
            { accessorKey: "serviceConnectionId", header: "Connection", cell: ({ row }) =>
              row.original.connectionNumber ?? row.original.serviceConnectionId },
            { accessorKey: "status", header: "Result", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { accessorKey: "invoiceNumber", header: "Invoice", cell: ({ row }) => row.original.invoiceNumber ?? "—" },
            { accessorKey: "reason", header: "Reason", cell: ({ row }) => row.original.reason ?? "—" },
          ]} /> : null}
        {canRead && current && finished(current.status) && <>
          <ErrorAlert message={jobResults.error?.message} onRetry={() => void jobResults.refetch()} />
          <DataTable data={jobResults.data?.content ?? []} searchable={false} loading={jobResults.isLoading}
            emptyMessage="No job results on this page."
            serverPage={jobResults.data && { index: resultPage, count: jobResults.data.totalPages,
              total: jobResults.data.totalElements, onChange: setResultPage }}
            columns={[
              { accessorKey: "serviceConnectionId", header: "Connection", cell: ({ row }) =>
                row.original.connectionNumber ?? row.original.serviceConnectionId },
              { accessorKey: "resultStatus", header: "Result", cell: ({ row }) => <StatusBadge status={row.original.resultStatus} /> },
              { accessorKey: "invoiceNumber", header: "Invoice", cell: ({ row }) => row.original.invoiceNumber ?? "—" },
              { accessorKey: "resultReason", header: "Reason", cell: ({ row }) => row.original.resultReason ?? "—" },
            ]} />
        </>}
        <ErrorAlert message={progress.error?.message ?? (running && progress.dataUpdatedAt >= pollUntil
          ? `Job ${current.id} has not finished. Resume status checks without submitting another job.` : null)}
          onRetry={() => {
            setPollUntil(Date.now() + 120_000);
            void progress.refetch();
          }} />
        <ErrorAlert message={current?.lastError} />
      </div>}
    </section>
  );
}
