"use client";

import {
  bulkIssueInvoices,
  createBulkIssuanceJob,
  createTariffPlan,
  createTariffPlanVersion,
  waitForBulkIssuanceJob,
  fetchIssuanceExceptions,
  issueInvoice,
  listBillingPeriods,
  listInvoices,
  getTariffPlan,
  listTariffPlans,
  type BillingPeriod,
  type TariffPlanDetail,
  type InvoiceSummary,
  type IssuanceException,
  type TariffPlanSummary,
} from "@/lib/api/billing";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function BillingAdminPage() {
  const tenantId = useActiveTenantId();
  const [periods, setPeriods] = useState<BillingPeriod[]>([]);
  const [tariffs, setTariffs] = useState<TariffPlanSummary[]>([]);
  const [selectedPeriodId, setSelectedPeriodId] = useState("");
  const [invoices, setInvoices] = useState<InvoiceSummary[]>([]);
  const [exceptions, setExceptions] = useState<IssuanceException[]>([]);
  const [canIssue, setCanIssue] = useState(false);
  const [canManageTariff, setCanManageTariff] = useState(false);
  const [canRead, setCanRead] = useState(true);
  const [newTariffName, setNewTariffName] = useState("");
  const [newTariffCode, setNewTariffCode] = useState("");
  const [newTariffClass, setNewTariffClass] = useState("");
  const [newTariffUnitPrice, setNewTariffUnitPrice] = useState("10");
  const [versionSourceTariffId, setVersionSourceTariffId] = useState("");
  const [versionEffectiveFrom, setVersionEffectiveFrom] = useState("2027-01-01");
  const [versionUnitPrice, setVersionUnitPrice] = useState("12");
  const [tieredTariffName, setTieredTariffName] = useState("");
  const [tieredTariffCode, setTieredTariffCode] = useState("");
  const [tieredFixedCharge, setTieredFixedCharge] = useState("2");
  const [tier1MaxUsage, setTier1MaxUsage] = useState("10");
  const [tier1UnitPrice, setTier1UnitPrice] = useState("5");
  const [tier2UnitPrice, setTier2UnitPrice] = useState("8");
  const [tieredVersionFixedCharge, setTieredVersionFixedCharge] = useState("2.5");
  const [tieredVersionTier1Max, setTieredVersionTier1Max] = useState("15");
  const [tieredVersionTier1Price, setTieredVersionTier1Price] = useState("6");
  const [tieredVersionTier2Price, setTieredVersionTier2Price] = useState("9");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [issueConnectionId, setIssueConnectionId] = useState("");
  const [issueTariffId, setIssueTariffId] = useState("");
  const [bulkSummary, setBulkSummary] = useState<string | null>(null);
  const [tariffDetail, setTariffDetail] = useState<TariffPlanDetail | null>(null);
  const [tariffDetailLoading, setTariffDetailLoading] = useState(false);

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
      setCanManageTariff(permissions === null || hasPermission(codes, Permission.tariffManage));

      const [periodPage, tariffPage] = await Promise.all([
        listBillingPeriods(activeTenantId),
        listTariffPlans(activeTenantId),
      ]);
      setPeriods(periodPage.content);
      setTariffs(tariffPage.content);
      if (tariffPage.content.length > 0) {
        setIssueTariffId((current) => current || tariffPage.content[0]?.id || "");
        setVersionSourceTariffId(
          (current) =>
            current || tariffPage.content.find((t) => t.status === "ACTIVE")?.id || tariffPage.content[0]?.id || "",
        );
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
    if (tenantId) {
      void load(tenantId, selectedPeriodId);
    }
  }, [tenantId, load, selectedPeriodId]);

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

      {tenantId && tariffs.length > 0 ? (
        <section className="space-y-2 rounded-lg border border-slate-200 bg-white p-4">
          <h2 className="text-lg font-medium text-slate-800">Tariff plans</h2>
          <table className="w-full border-collapse text-sm">
            <thead>
              <tr className="border-b border-slate-200 text-left text-slate-600">
                <th className="py-2 pr-2">Code</th>
                <th className="py-2 pr-2">Name</th>
                <th className="py-2 pr-2">Customer class</th>
                <th className="py-2 pr-2">Status</th>
                <th className="py-2 pr-2">Rules</th>
              </tr>
            </thead>
            <tbody>
              {tariffs.map((tariff) => (
                <tr key={tariff.id} className="border-b border-slate-100">
                  <td className="py-2 pr-2">{tariff.code}</td>
                  <td className="py-2 pr-2">{tariff.name}</td>
                  <td className="py-2 pr-2">{tariff.customerClass ?? "—"}</td>
                  <td className="py-2 pr-2">{tariff.status}</td>
                  <td className="py-2 pr-2">
                    {tenantId ? (
                      <button
                        type="button"
                        className="text-sky-800 hover:underline"
                        onClick={() => {
                          setTariffDetailLoading(true);
                          setTariffDetail(null);
                          void getTariffPlan(tenantId, tariff.id)
                            .then(setTariffDetail)
                            .catch((err) =>
                              setError(err instanceof Error ? err.message : "Failed to load rules"),
                            )
                            .finally(() => setTariffDetailLoading(false));
                        }}
                      >
                        View
                      </button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {tariffDetailLoading ? (
            <p className="mt-2 text-xs text-slate-500">Loading tariff rules…</p>
          ) : null}
          {tariffDetail ? (
            <div className="mt-3 rounded border border-slate-200 bg-slate-50 p-3 text-xs">
              <p className="font-medium text-slate-800">
                {tariffDetail.plan.code} — {tariffDetail.plan.name} ({tariffDetail.plan.status})
              </p>
              {tariffDetail.rules.length === 0 ? (
                <p className="mt-1 text-slate-600">No rules on this plan.</p>
              ) : (
                <table className="mt-2 w-full border-collapse">
                  <thead>
                    <tr className="border-b text-left text-slate-600">
                      <th className="py-1 pr-2">Min m³</th>
                      <th className="py-1 pr-2">Max m³</th>
                      <th className="py-1 pr-2">Unit price</th>
                      <th className="py-1 pr-2">Fixed</th>
                      <th className="py-1 pr-2">Type</th>
                    </tr>
                  </thead>
                  <tbody>
                    {tariffDetail.rules.map((rule) => (
                      <tr key={rule.id} className="border-b border-slate-200">
                        <td className="py-1 pr-2">{rule.minimumUsage}</td>
                        <td className="py-1 pr-2">{rule.maximumUsage ?? "∞"}</td>
                        <td className="py-1 pr-2">{rule.unitPrice}</td>
                        <td className="py-1 pr-2">{rule.fixedCharge ?? "—"}</td>
                        <td className="py-1 pr-2">{rule.calculationType}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          ) : null}
        </section>
      ) : null}

      {tenantId && canManageTariff ? (
        <section className="space-y-2 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
          <h2 className="text-lg font-medium text-slate-800">Create linear tariff</h2>
          <div className="flex flex-wrap items-end gap-2">
            <label className="flex flex-col gap-1">
              Name
              <input
                className="rounded border border-slate-300 px-2 py-1"
                value={newTariffName}
                onChange={(e) => setNewTariffName(e.target.value)}
              />
            </label>
            <label className="flex flex-col gap-1">
              Code
              <input
                className="rounded border border-slate-300 px-2 py-1"
                value={newTariffCode}
                onChange={(e) => setNewTariffCode(e.target.value)}
              />
            </label>
            <label className="flex flex-col gap-1">
              Customer class
              <input
                className="w-32 rounded border border-slate-300 px-2 py-1"
                value={newTariffClass}
                onChange={(e) => setNewTariffClass(e.target.value)}
                placeholder="optional"
              />
            </label>
            <label className="flex flex-col gap-1">
              Unit price
              <input
                className="w-24 rounded border border-slate-300 px-2 py-1"
                value={newTariffUnitPrice}
                onChange={(e) => setNewTariffUnitPrice(e.target.value)}
              />
            </label>
            <button
              type="button"
              className="rounded bg-sky-700 px-3 py-1.5 text-white hover:bg-sky-800"
              onClick={() => {
                if (!tenantId || !newTariffName.trim() || !newTariffCode.trim()) {
                  return;
                }
                const unitPrice = Number.parseFloat(newTariffUnitPrice);
                if (Number.isNaN(unitPrice)) {
                  setError("Unit price must be a number");
                  return;
                }
                void createTariffPlan(tenantId, {
                  name: newTariffName.trim(),
                  code: newTariffCode.trim(),
                  effectiveFrom: "2026-01-01T00:00:00Z",
                  unitPrice,
                  customerClass: newTariffClass.trim() || undefined,
                })
                  .then(() => load(tenantId, selectedPeriodId))
                  .then(() => {
                    setNewTariffName("");
                    setNewTariffCode("");
                    setNewTariffClass("");
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Create tariff failed"),
                  );
              }}
            >
              Create tariff
            </button>
          </div>
          {tariffs.length > 0 ? (
            <div className="mt-4 border-t border-slate-200 pt-4">
              <h3 className="font-medium text-slate-800">New linear version (same code)</h3>
              <p className="text-xs text-slate-600">
                Creates a successor plan, deactivates the prior row for the same code, and sets effective dates.
              </p>
              <div className="mt-2 flex flex-wrap items-end gap-2">
                <label className="flex flex-col gap-1">
                  Source plan
                  <select
                    className="rounded border border-slate-300 px-2 py-1"
                    value={versionSourceTariffId}
                    onChange={(e) => setVersionSourceTariffId(e.target.value)}
                  >
                    {tariffs.map((t) => (
                      <option key={t.id} value={t.id}>
                        {t.code} — {t.name} ({t.status})
                      </option>
                    ))}
                  </select>
                </label>
                <label className="flex flex-col gap-1">
                  Effective from (UTC date)
                  <input
                    type="date"
                    className="rounded border border-slate-300 px-2 py-1"
                    value={versionEffectiveFrom}
                    onChange={(e) => setVersionEffectiveFrom(e.target.value)}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  New unit price
                  <input
                    className="w-24 rounded border border-slate-300 px-2 py-1"
                    value={versionUnitPrice}
                    onChange={(e) => setVersionUnitPrice(e.target.value)}
                  />
                </label>
                <button
                  type="button"
                  className="rounded bg-emerald-700 px-3 py-1.5 text-white hover:bg-emerald-800"
                  onClick={() => {
                    if (!tenantId || !versionSourceTariffId) {
                      return;
                    }
                    const unitPrice = Number.parseFloat(versionUnitPrice);
                    if (Number.isNaN(unitPrice)) {
                      setError("Version unit price must be a number");
                      return;
                    }
                    void createTariffPlanVersion(tenantId, versionSourceTariffId, {
                      effectiveFrom: `${versionEffectiveFrom}T00:00:00Z`,
                      unitPrice,
                    })
                      .then(() => load(tenantId, selectedPeriodId))
                      .catch((err) =>
                        setError(err instanceof Error ? err.message : "Tariff version failed"),
                      );
                  }}
                >
                  Create version
                </button>
              </div>
            </div>
          ) : null}
          <div className="mt-4 border-t border-slate-200 pt-4">
            <h3 className="font-medium text-slate-800">Create tiered tariff (two blocks)</h3>
            <p className="text-xs text-slate-600">
              Block 1: 0 → max m³; block 2: above max. Open-ended second tier matches backend tiered plans.
            </p>
            <div className="mt-2 flex flex-wrap items-end gap-2">
              <label className="flex flex-col gap-1">
                Name
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  value={tieredTariffName}
                  onChange={(e) => setTieredTariffName(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1">
                Code
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  value={tieredTariffCode}
                  onChange={(e) => setTieredTariffCode(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1">
                Fixed charge
                <input
                  className="w-24 rounded border border-slate-300 px-2 py-1"
                  value={tieredFixedCharge}
                  onChange={(e) => setTieredFixedCharge(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1">
                Tier 1 max (m³)
                <input
                  className="w-24 rounded border border-slate-300 px-2 py-1"
                  value={tier1MaxUsage}
                  onChange={(e) => setTier1MaxUsage(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1">
                Tier 1 price
                <input
                  className="w-24 rounded border border-slate-300 px-2 py-1"
                  value={tier1UnitPrice}
                  onChange={(e) => setTier1UnitPrice(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1">
                Tier 2+ price
                <input
                  className="w-24 rounded border border-slate-300 px-2 py-1"
                  value={tier2UnitPrice}
                  onChange={(e) => setTier2UnitPrice(e.target.value)}
                />
              </label>
              <button
                type="button"
                className="rounded bg-indigo-700 px-3 py-1.5 text-white hover:bg-indigo-800"
                onClick={() => {
                  if (!tenantId || !tieredTariffName.trim() || !tieredTariffCode.trim()) {
                    return;
                  }
                  const tier1Max = Number.parseFloat(tier1MaxUsage);
                  const t1 = Number.parseFloat(tier1UnitPrice);
                  const t2 = Number.parseFloat(tier2UnitPrice);
                  const fixed = Number.parseFloat(tieredFixedCharge);
                  if ([tier1Max, t1, t2, fixed].some((n) => Number.isNaN(n))) {
                    setError("Tiered tariff values must be numbers");
                    return;
                  }
                  void createTariffPlan(tenantId, {
                    name: tieredTariffName.trim(),
                    code: tieredTariffCode.trim(),
                    effectiveFrom: "2026-01-01T00:00:00Z",
                    fixedCharge: fixed,
                    tiers: [
                      { minimumUsage: 0, maximumUsage: tier1Max, unitPrice: t1 },
                      { minimumUsage: tier1Max, unitPrice: t2 },
                    ],
                  })
                    .then(() => load(tenantId, selectedPeriodId))
                    .then(() => {
                      setTieredTariffName("");
                      setTieredTariffCode("");
                    })
                    .catch((err) =>
                      setError(err instanceof Error ? err.message : "Create tiered tariff failed"),
                    );
                }}
              >
                Create tiered tariff
              </button>
            </div>
          </div>
          {tariffs.length > 0 ? (
            <div className="mt-4 border-t border-slate-200 pt-4">
              <h3 className="font-medium text-slate-800">New tiered version (same code)</h3>
              <div className="mt-2 flex flex-wrap items-end gap-2">
                <label className="flex flex-col gap-1">
                  Source plan
                  <select
                    className="rounded border border-slate-300 px-2 py-1"
                    value={versionSourceTariffId}
                    onChange={(e) => setVersionSourceTariffId(e.target.value)}
                  >
                    {tariffs.map((t) => (
                      <option key={t.id} value={t.id}>
                        {t.code} — {t.name} ({t.status})
                      </option>
                    ))}
                  </select>
                </label>
                <label className="flex flex-col gap-1">
                  Effective from
                  <input
                    type="date"
                    className="rounded border border-slate-300 px-2 py-1"
                    value={versionEffectiveFrom}
                    onChange={(e) => setVersionEffectiveFrom(e.target.value)}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  Fixed charge
                  <input
                    className="w-24 rounded border border-slate-300 px-2 py-1"
                    value={tieredVersionFixedCharge}
                    onChange={(e) => setTieredVersionFixedCharge(e.target.value)}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  Tier 1 max
                  <input
                    className="w-24 rounded border border-slate-300 px-2 py-1"
                    value={tieredVersionTier1Max}
                    onChange={(e) => setTieredVersionTier1Max(e.target.value)}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  Tier 1 price
                  <input
                    className="w-24 rounded border border-slate-300 px-2 py-1"
                    value={tieredVersionTier1Price}
                    onChange={(e) => setTieredVersionTier1Price(e.target.value)}
                  />
                </label>
                <label className="flex flex-col gap-1">
                  Tier 2+ price
                  <input
                    className="w-24 rounded border border-slate-300 px-2 py-1"
                    value={tieredVersionTier2Price}
                    onChange={(e) => setTieredVersionTier2Price(e.target.value)}
                  />
                </label>
                <button
                  type="button"
                  className="rounded bg-indigo-900 px-3 py-1.5 text-white hover:bg-indigo-950"
                  onClick={() => {
                    if (!tenantId || !versionSourceTariffId) {
                      return;
                    }
                    const tier1Max = Number.parseFloat(tieredVersionTier1Max);
                    const t1 = Number.parseFloat(tieredVersionTier1Price);
                    const t2 = Number.parseFloat(tieredVersionTier2Price);
                    const fixed = Number.parseFloat(tieredVersionFixedCharge);
                    if ([tier1Max, t1, t2, fixed].some((n) => Number.isNaN(n))) {
                      setError("Tiered version values must be numbers");
                      return;
                    }
                    void createTariffPlanVersion(tenantId, versionSourceTariffId, {
                      effectiveFrom: `${versionEffectiveFrom}T00:00:00Z`,
                      fixedCharge: fixed,
                      name: "Tiered successor",
                      tiers: [
                        { minimumUsage: 0, maximumUsage: tier1Max, unitPrice: t1 },
                        { minimumUsage: tier1Max, unitPrice: t2 },
                      ],
                    })
                      .then(() => load(tenantId, selectedPeriodId))
                      .catch((err) =>
                        setError(err instanceof Error ? err.message : "Tiered version failed"),
                      );
                  }}
                >
                  Create tiered version
                </button>
              </div>
            </div>
          ) : null}
        </section>
      ) : null}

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
                    {tariff.name} ({tariff.code}
                    {tariff.customerClass ? ` · ${tariff.customerClass}` : ""})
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