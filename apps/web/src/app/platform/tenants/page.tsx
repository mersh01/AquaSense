"use client";

import {
  activatePlatformTenant,
  approveTenantLifecycleRequest,
  rejectTenantLifecycleRequest,
  listPendingTenantLifecycleRequests,
  listPlatformTenants,
  setNationalReportingParticipant,
  suspendPlatformTenant,
  type PlatformTenant,
  type TenantLifecycleRequest,
} from "@/lib/api/platform-tenants";
import { getNationalIndicatorsAsPlatformOperator } from "@/lib/api/reports";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function PlatformTenantsPage() {
  const [tenants, setTenants] = useState<PlatformTenant[]>([]);
  const [loading, setLoading] = useState(true);
  const [forbidden, setForbidden] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [actingId, setActingId] = useState<string | null>(null);
  const [pendingLifecycle, setPendingLifecycle] = useState<TenantLifecycleRequest[]>([]);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    setForbidden(false);
    try {
      const [data, pending] = await Promise.all([
        listPlatformTenants(),
        listPendingTenantLifecycleRequests().catch(() => []),
      ]);
      setTenants(data);
      setPendingLifecycle(pending);
    } catch (e) {
      const message = e instanceof Error ? e.message : "Failed to load";
      if (message.includes("(403)")) {
        setForbidden(true);
        setTenants([]);
      } else {
        setError(message);
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  async function runAction(id: string, action: () => Promise<PlatformTenant>) {
    setActingId(id);
    setError(null);
    try {
      const updated = await action();
      setTenants((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
    } catch (e) {
      setError(e instanceof Error ? e.message : "Action failed");
    } finally {
      setActingId(null);
    }
  }

  return (
    <div className="mx-auto max-w-5xl space-y-6 p-6">
      <div>
        <p className="text-sm text-slate-500">
          <Link href="/" className="text-sky-700 hover:underline">
            Home
          </Link>
        </p>
        <h1 className="mt-2 text-2xl font-semibold text-slate-900">Platform tenants</h1>
        <p className="text-sm text-slate-600">
          Requires platform operator credentials. Manage lifecycle and national reporting participation
          without a tenant context.
        </p>
      </div>

      {loading && <p className="text-sm text-slate-500">Loading…</p>}

      {forbidden && (
        <div className="rounded-md border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">
          This page is only available to platform operators (
          <code className="text-xs">ROLE_PLATFORM_OPERATOR</code>). Sign in as the platform user or
          use the REST API.
        </div>
      )}

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {!loading && !forbidden && pendingLifecycle.length > 0 ? (
        <section className="rounded-lg border border-amber-200 bg-amber-50 p-4">
          <h2 className="text-sm font-medium text-amber-950">Pending lifecycle approvals</h2>
          <p className="mt-1 text-xs text-amber-900">
            When maker-checker is enabled, suspend/activate stay pending until a different platform
            operator approves.
          </p>
          <ul className="mt-3 space-y-2 text-sm">
            {pendingLifecycle.map((row) => (
              <li key={row.id} className="flex flex-wrap items-center gap-2">
                <span className="font-mono text-xs">{row.tenantId}</span>
                <span>
                  {row.action} requested by {row.requestedByPrincipal}
                </span>
                <button
                  type="button"
                  className="rounded-md border border-amber-300 bg-white px-2 py-0.5 text-xs font-medium"
                  onClick={() =>
                    void approveTenantLifecycleRequest(row.id)
                      .then(() => load())
                      .catch((e) => setError(e instanceof Error ? e.message : "Approve failed"))
                  }
                >
                  Approve
                </button>
                <button
                  type="button"
                  className="rounded-md border border-slate-300 bg-white px-2 py-0.5 text-xs font-medium text-slate-700"
                  onClick={() =>
                    void rejectTenantLifecycleRequest(row.id)
                      .then(() => load())
                      .catch((e) => setError(e instanceof Error ? e.message : "Reject failed"))
                  }
                >
                  Reject
                </button>
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      {!loading && !forbidden && tenants.length > 0 && (
        <section className="overflow-x-auto rounded-lg border border-slate-200 bg-white shadow-sm">
          <table className="min-w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-600">
              <tr>
                <th className="px-4 py-3 font-medium">Utility</th>
                <th className="px-4 py-3 font-medium">Code</th>
                <th className="px-4 py-3 font-medium">Status</th>
                <th className="px-4 py-3 font-medium">National reporting</th>
                <th className="px-4 py-3 font-medium">Actions</th>
              </tr>
            </thead>
            <tbody>
              {tenants.map((tenant) => (
                <tr key={tenant.id} className="border-b border-slate-100 last:border-0">
                  <td className="px-4 py-3 font-medium text-slate-900">{tenant.name}</td>
                  <td className="px-4 py-3 font-mono text-xs text-slate-700">{tenant.code}</td>
                  <td className="px-4 py-3">
                    <StatusBadge status={tenant.status} />
                  </td>
                  <td className="px-4 py-3">
                    {tenant.nationalReportingParticipant ? "Participating" : "Opted out"}
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex flex-wrap gap-2">
                      {tenant.status === "ACTIVE" ? (
                        <ActionButton
                          disabled={actingId === tenant.id}
                          label="Suspend"
                          onClick={() => runAction(tenant.id, () => suspendPlatformTenant(tenant.id))}
                        />
                      ) : (
                        <ActionButton
                          disabled={actingId === tenant.id}
                          label="Activate"
                          onClick={() => runAction(tenant.id, () => activatePlatformTenant(tenant.id))}
                        />
                      )}
                      <ActionButton
                        disabled={actingId === tenant.id}
                        label={
                          tenant.nationalReportingParticipant
                            ? "Opt out of national"
                            : "Opt in to national"
                        }
                        onClick={() =>
                          runAction(tenant.id, () =>
                            setNationalReportingParticipant(
                              tenant.id,
                              !tenant.nationalReportingParticipant,
                            ),
                          )
                        }
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}

      <PlatformNationalPreview />
    </div>
  );
}

function StatusBadge({ status }: { status: string }) {
  const tone =
    status === "ACTIVE"
      ? "bg-emerald-50 text-emerald-800 ring-emerald-200"
      : "bg-amber-50 text-amber-900 ring-amber-200";
  return (
    <span className={`inline-flex rounded-full px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${tone}`}>
      {status}
    </span>
  );
}

function ActionButton({
  label,
  onClick,
  disabled,
}: {
  label: string;
  onClick: () => void;
  disabled?: boolean;
}) {
  return (
    <button
      type="button"
      disabled={disabled}
      onClick={() => void onClick()}
      className="rounded-md border border-slate-200 bg-white px-2 py-1 text-xs font-medium text-slate-800 hover:bg-slate-50 disabled:opacity-50"
    >
      {label}
    </button>
  );
}

function PlatformNationalPreview() {
  const [summary, setSummary] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let cancelled = false;
    void getNationalIndicatorsAsPlatformOperator()
      .then((report) => {
        if (!cancelled) {
          setSummary(
            `${report.participatingTenantCount} participating tenants · outstanding billed ${report.totals.outstandingBilledAmount}`,
          );
        }
      })
      .catch((e) => {
        if (!cancelled) {
          setError(e instanceof Error ? e.message : "Could not load national indicators");
        }
      });
    return () => {
      cancelled = true;
    };
  }, []);

  if (error) {
    return null;
  }
  if (!summary) {
    return null;
  }
  return (
    <p className="text-xs text-slate-500">
      National aggregate preview: {summary}.{" "}
      <Link href="/admin/national-reports" className="text-sky-700 hover:underline">
        Tenant-scoped national reports
      </Link>
    </p>
  );
}