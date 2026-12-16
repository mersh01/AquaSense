"use client";

import {
  bulkIssueInvoices,
  createBulkIssuanceJob,
  waitForBulkIssuanceJob,
  fetchIssuanceExceptions,
  issueInvoice,
  listBillingPeriods,
  listInvoices,
  listTariffPlans,
  type BillingPeriod,
  type InvoiceSummary,
  type IssuanceException,
  type TariffPlanSummary,
} from "@/lib/api/billing";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function BillingAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [periods, setPeriods] = useState<BillingPeriod[]>([]);
  const [tariffs, setTariffs] = useState<TariffPlanSummary[]>([]);
  const [selectedPeriodId, setSelectedPeriodId] = useState("");
  const [invoices, setInvoices] = useState<InvoiceSummary[]>([]);
  const [exceptions, setExceptions] = useState<IssuanceException[]>([]);
  const [canIssue, setCanIssue] = useState(false);
  const [canRead, setCanRead] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [issueConnectionId, setIssueConnectionId] = useState("");
  const [issueTariffId, setIssueTariffId] = useState("");
  const [bulkSummary, setBulkSummary] = useState<string | null>(null);

  const load = useCallback(async (activeTenantId: string, periodId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const codes = permissions?.permissionCodes ?? [];
      const readInvoices =
        permissions === null || hasPermission(codes, Permission.billingInvoiceRead);
      const preview =
        permissions === null || hasPermission(codes, Permission.billingPreviewRead);
      setCanRead(readInvoices);
      setCanIssue(permissions === null || hasPermission(codes, Permission.billingInvoiceIssue));

      const [periodPage, tariffPage] = await Promise.all([
        listBillingPeriods(activeTenantId),
        listTariffPlans(activeTenantId),
      ]);
      setPeriods(periodPage.content);
      setTariffs(tariffPage.content);
      if (tariffPage.content.length > 0) {
        setIssueTariffId((current) => current || tariffPage.content[0]?.id || "");
      }

      let effectivePeriodId = periodId;
      if (!effectivePeriodId) {
        effectivePeriodId =
          periodPage.content.find((p) => p.status === "OPEN")?.id ||
          periodPage.content[0]?.id ||
          "";
        if (effectivePeriodId) {
          setSelectedPeriodId(effectivePeriodId);
          return;
        }
      }

      if (!effectivePeriodId) {
        setInvoices([]);
        setExceptions([]);
        return;
      }

      const tasks: Promise<void>[] = [];
      if (readInvoices) {
        tasks.push(
          listInvoices(activeTenantId, { billingPeriodId: effectivePeriodId, size: 50 }).then(
            (page) => {
              setInvoices(page.content);
            },
          ),
        );
      } else {
        setInvoices([]);
      }
      if (preview) {
        tasks.push(
          fetchIssuanceExceptions(activeTenantId, effectivePeriodId).then((report) => {
            setExceptions(report.exceptions);
          }),
        );
      } else {
        setExceptions([]);
      }
      await Promise.all(tasks);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Failed to load billing data");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id, selectedPeriodId);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load, selectedPeriodId]);

  return (
    <div className="space-y-8">
      <h1 className="text-2xl font-semibold text-slate-900">Billing</h1>
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header.</p>
      ) : null}
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      {tenantId && canRead ? (
        <section className="space-y-3 rounded-lg border border-slate-200 bg-white p-4">
          <h2 className="text-lg font-medium text-slate-800">Billing period</h2>
          <select
            className="rounded border border-slate-300 px-2 py-1 text-sm"
            value={selectedPeriodId}
            onChange={(event) => setSelectedPeriodId(event.target.value)}
          >
            {periods.map((period) => (
              <option key={period.id} value={period.id}>
                {period.name} ({period.status}) — {period.startDate} → {period.endDate}
              </option>
            ))}
          </select>
        </section>
      ) : null}

      {tenantId && exceptions.length > 0 ? (
        <section className="space-y-2">
          <h2 className="text-lg font-medium text-slate-800">Issuance exceptions</h2>
          <p className="text-sm text-slate-600">
            Active connections without an invoice for the selected open period.
          </p>
          <table className="w-full border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-left text-slate-600">
                <th className="py-2 pr-2">Connection</th>
                <th className="py-2 pr-2">Codes</th>
              </tr>
            </thead>
            <tbody>
              {exceptions.map((row) => (
                <tr key={row.serviceConnectionId} className="border-b border-slate-100">
                  <td className="py-2 pr-2 font-mono text-xs">
                    <Link
                      href={`/admin/connections/${row.serviceConnectionId}`}
                      className="text-sky-800 hover:underline"
                    >
                      {row.serviceConnectionId}
                    </Link>
                  </td>
                  <td className="py-2 pr-2">{row.exceptionCodes.join(", ")}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      ) : tenantId && selectedPeriodId ? (
        <p className="text-sm text-slate-500">No issuance exceptions on the current connection page.</p>
      ) : null}

      {tenantId && canIssue && selectedPeriodId && issueTariffId ? (
        <section className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 p-4">
          <h2 className="text-lg font-medium text-slate-800">Bulk issue (page of connections)</h2>
          <p className="text-sm text-slate-600">
            Issues invoices for active connections on the current page that have a meter and no invoice yet.
          </p>
          <button
            type="button"
            className="mr-2 rounded border border-amber-800 px-3 py-1.5 text-sm text-amber-900 hover:bg-amber-100"
            onClick={() => {
              if (!tenantId) {
                return;
              }
              void (async () => {
                try {
                  const started = await createBulkIssuanceJob(tenantId, {
                    tariffPlanId: issueTariffId,
                    billingPeriodId: selectedPeriodId,
                    pageSize: 50,
                    maxConnections: 500,
                  });
                  setBulkSummary(`Job ${started.id} started (${started.status})…`);
                  const job = await waitForBulkIssuanceJob(tenantId, started.id);
                  setBulkSummary(
                    `Job ${job.id} ${job.status}: issued ${job.issuedCount}, skipped ${job.skippedCount}, failed ${job.failedCount}.`,
                  );
                  await load(tenantId, selectedPeriodId);
                } catch (jobError) {
                  setError(jobError instanceof Error ? jobError.message : "Bulk job failed");
                }
              })();
            }}
          >
            Run full bulk job
          </button>
          <button
            type="button"
            className="rounded bg-amber-700 px-3 py-1.5 text-sm text-white hover:bg-amber-800"
            onClick={() => {
              if (!tenantId) {
                return;
              }
              void (async () => {
                try {
                  const report = await bulkIssueInvoices(tenantId, {
                    tariffPlanId: issueTariffId,
                    billingPeriodId: selectedPeriodId,
                    page: 0,
                    size: 50,
                  });
                  setBulkSummary(
                    `Issued ${report.issuedCount}, skipped ${report.skippedCount}, failed ${report.failedCount}.`,
                  );
                  await load(tenantId, selectedPeriodId);
                } catch (bulkError) {
                  setError(bulkError instanceof Error ? bulkError.message : "Bulk issue failed");
                }
              })();
            }}
          >
            Run bulk issue
          </button>
          {bulkSummary ? <p className="text-sm text-slate-700">{bulkSummary}</p> : null}
        </section>
      ) : null}

      {tenantId && canIssue && selectedPeriodId ? (
        <section className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-4">
          <h2 className="text-lg font-medium text-slate-800">Issue invoice</h2>
          <form
            className="flex flex-wrap items-end gap-2 text-sm"
            onSubmit={(event) => {
              event.preventDefault();
              if (!tenantId || !issueConnectionId || !issueTariffId) {
                return;
              }
              void (async () => {
                try {
                  const issued = await issueInvoice(tenantId, {
                    tariffPlanId: issueTariffId,
                    billingPeriodId: selectedPeriodId,
                    serviceConnectionId: issueConnectionId,
                  });
                  setIssueConnectionId("");
                  await load(tenantId, selectedPeriodId);
                  window.location.href = `/admin/billing/invoices/${issued.id}`;
                } catch (submitError) {
                  setError(
                    submitError instanceof Error ? submitError.message : "Issue invoice failed",
                  );
                }
              })();
            }}
          >
            <label className="flex flex-col gap-1">
              Service connection ID
              <input
                className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
                value={issueConnectionId}
                onChange={(e) => setIssueConnectionId(e.target.value)}
                required
              />
            </label>
            <label className="flex flex-col gap-1">
              Tariff plan
              <select
                className="rounded border border-slate-300 px-2 py-1"
                value={issueTariffId}
                onChange={(e) => setIssueTariffId(e.target.value)}
                required
              >
                <option value="">Select tariff</option>
                {tariffs.map((tariff) => (
                  <option key={tariff.id} value={tariff.id}>
                    {tariff.name} ({tariff.code})
                  </option>
                ))}
              </select>
            </label>
            <button
              type="submit"
              className="rounded bg-sky-700 px-3 py-1.5 text-white hover:bg-sky-800"
            >
              Issue
            </button>
          </form>
        </section>
      ) : null}

      {tenantId && canRead ? (
        <section className="space-y-2">
          <h2 className="text-lg font-medium text-slate-800">Invoices</h2>
          {invoices.length === 0 ? (
            <p className="text-sm text-slate-500">No invoices for this period.</p>
          ) : (
            <table className="w-full border-collapse text-sm">
              <thead>
                <tr className="border-b border-slate-200 text-left text-slate-600">
                  <th className="py-2 pr-2">Number</th>
                  <th className="py-2 pr-2">Total</th>
                  <th className="py-2 pr-2">Balance due</th>
                  <th className="py-2 pr-2">Status</th>
                  <th className="py-2 pr-2">Issue date</th>
                </tr>
              </thead>
              <tbody>
                {invoices.map((inv) => (
                  <tr key={inv.id} className="border-b border-slate-100">
                    <td className="py-2 pr-2">
                      <Link
                        href={`/admin/billing/invoices/${inv.id}`}
                        className="font-medium text-sky-800 hover:underline"
                      >
                        {inv.invoiceNumber}
                      </Link>
                    </td>
                    <td className="py-2 pr-2">
                      {inv.totalAmount} {inv.currencyCode}
                    </td>
                    <td className="py-2 pr-2">
                      {inv.balanceDue} {inv.currencyCode}
                    </td>
                    <td className="py-2 pr-2">{inv.status}</td>
                    <td className="py-2 pr-2">{inv.issueDate}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      ) : null}
    </div>
  );
}