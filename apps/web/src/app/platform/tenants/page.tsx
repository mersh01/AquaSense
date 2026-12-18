"use client";

import {
  activatePlatformTenant,
  approveTenantLifecycleRequest,
  createPlatformTenant,
  exportPlatformTenant,
  fetchPlatformPublicInfo,
  getPlatformTenantWorkload,
  updatePlatformTenantQuotas,
  rejectTenantLifecycleRequest,
  listPendingTenantLifecycleRequests,
  grantPlatformTenantMembership,
  listPlatformTenants,
  setNationalReportingParticipant,
  suspendPlatformTenant,
  type PlatformTenant,
  type TenantLifecycleRequest,
  type TenantWorkloadLimits,
  type TenantWorkloadSnapshot,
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
  const [lifecycleRequiresApproval, setLifecycleRequiresApproval] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [createName, setCreateName] = useState("");
  const [createCode, setCreateCode] = useState("");
  const [createTimezone, setCreateTimezone] = useState("Africa/Addis_Ababa");
  const [createCurrency, setCreateCurrency] = useState("ETB");
  const [creating, setCreating] = useState(false);
  const [workloadTenant, setWorkloadTenant] = useState<PlatformTenant | null>(null);
  const [membershipTenant, setMembershipTenant] = useState<PlatformTenant | null>(null);
  const [membershipSuccess, setMembershipSuccess] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    setForbidden(false);
    try {
      const [data, pending, info] = await Promise.all([
        listPlatformTenants(),
        listPendingTenantLifecycleRequests().catch(() => []),
        fetchPlatformPublicInfo().catch(() => ({ tenantLifecycleRequiresApproval: false })),
      ]);
      setTenants(data);
      setPendingLifecycle(pending);
      setLifecycleRequiresApproval(Boolean(info.tenantLifecycleRequiresApproval));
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

  async function runAction(
    id: string,
    action: () => Promise<PlatformTenant>,
    options?: { reloadAfter?: boolean },
  ) {
    setActingId(id);
    setError(null);
    try {
      const updated = await action();
      setTenants((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
      if (options?.reloadAfter) {
        await load();
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Action failed");
    } finally {
      setActingId(null);
    }
  }

  async function downloadExport(tenant: PlatformTenant) {
    setActingId(tenant.id);
    setError(null);
    try {
      const blob = await exportPlatformTenant(tenant.id);
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = `aquasense-tenant-${tenant.code}-export.json`;
      anchor.click();
      URL.revokeObjectURL(url);
    } catch (e) {
      setError(e instanceof Error ? e.message : "Export failed");
    } finally {
      setActingId(null);
    }
  }

  async function submitCreateTenant(event: React.FormEvent) {
    event.preventDefault();
    setCreating(true);
    setError(null);
    try {
      const created = await createPlatformTenant({
        name: createName.trim(),
        code: createCode.trim().toUpperCase(),
        timezone: createTimezone.trim(),
        currencyCode: createCurrency.trim().toUpperCase(),
      });
      setTenants((prev) => [...prev, created].sort((a, b) => a.name.localeCompare(b.name)));
      setCreateOpen(false);
      setCreateName("");
      setCreateCode("");
    } catch (e) {
      setError(e instanceof Error ? e.message : "Create failed");
    } finally {
      setCreating(false);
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
          Requires platform operator credentials. Create utilities, grant Keycloak users access to a
          tenant (e.g. tenant administrator), and manage lifecycle without a tenant context.
        </p>
      </div>

      {membershipSuccess ? (
        <div className="rounded-md border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900">
          {membershipSuccess}
        </div>
      ) : null}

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

      {!loading && !forbidden && lifecycleRequiresApproval ? (
        <p className="rounded-md border border-slate-200 bg-slate-50 px-3 py-2 text-xs text-slate-700">
          Maker-checker is <strong>enabled</strong>: suspend and activate create a pending request for
          another platform operator to approve.
        </p>
      ) : null}

      {!loading && !forbidden ? (
        <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-sm font-medium text-slate-900">Create utility tenant</h2>
            <button
              type="button"
              className="text-xs font-medium text-sky-700 hover:underline"
              onClick={() => setCreateOpen((v) => !v)}
            >
              {createOpen ? "Hide form" : "New tenant"}
            </button>
          </div>
          {createOpen ? (
            <form className="mt-3 grid gap-3 sm:grid-cols-2" onSubmit={(e) => void submitCreateTenant(e)}>
              <label className="block text-xs text-slate-600">
                Name
                <input
                  required
                  maxLength={200}
                  value={createName}
                  onChange={(e) => setCreateName(e.target.value)}
                  className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
                />
              </label>
              <label className="block text-xs text-slate-600">
                Code
                <input
                  required
                  maxLength={50}
                  value={createCode}
                  onChange={(e) => setCreateCode(e.target.value)}
                  className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm font-mono"
                />
              </label>
              <label className="block text-xs text-slate-600">
                Timezone
                <input
                  required
                  maxLength={100}
                  value={createTimezone}
                  onChange={(e) => setCreateTimezone(e.target.value)}
                  className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
                />
              </label>
              <label className="block text-xs text-slate-600">
                Currency (ISO 4217)
                <input
                  required
                  minLength={3}
                  maxLength={3}
                  value={createCurrency}
                  onChange={(e) => setCreateCurrency(e.target.value)}
                  className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm font-mono uppercase"
                />
              </label>
              <div className="sm:col-span-2">
                <button
                  type="submit"
                  disabled={creating}
                  className="rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
                >
                  {creating ? "Creating…" : "Create tenant"}
                </button>
              </div>
            </form>
          ) : null}
        </section>
      ) : null}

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
                          onClick={() =>
                            runAction(tenant.id, () => suspendPlatformTenant(tenant.id), {
                              reloadAfter: lifecycleRequiresApproval,
                            })
                          }
                        />
                      ) : (
                        <ActionButton
                          disabled={actingId === tenant.id}
                          label="Activate"
                          onClick={() =>
                            runAction(tenant.id, () => activatePlatformTenant(tenant.id), {
                              reloadAfter: lifecycleRequiresApproval,
                            })
                          }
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
                      <ActionButton
                        disabled={actingId === tenant.id}
                        label="Export JSON"
                        onClick={() => void downloadExport(tenant)}
                      />
                      <ActionButton
                        disabled={actingId === tenant.id}
                        label="Quotas"
                        onClick={() => setWorkloadTenant(tenant)}
                      />
                      <ActionButton
                        disabled={actingId === tenant.id}
                        label="Grant access"
                        onClick={() => {
                          setMembershipSuccess(null);
                          setMembershipTenant(tenant);
                        }}
                      />
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      )}

      {workloadTenant ? (
        <TenantWorkloadPanel
          tenant={workloadTenant}
          onClose={() => setWorkloadTenant(null)}
          onError={(message) => setError(message)}
        />
      ) : null}

      {membershipTenant ? (
        <GrantTenantMembershipPanel
          tenant={membershipTenant}
          onClose={() => setMembershipTenant(null)}
          onError={(message) => setError(message)}
          onSuccess={(message) => {
            setMembershipSuccess(message);
            setMembershipTenant(null);
            setError(null);
          }}
        />
      ) : null}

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

function formatLimit(limit: number | null): string {
  return limit === null ? "∞" : String(limit);
}

function resourceStatus(
  snapshot: TenantWorkloadSnapshot | null,
  resource: string,
): string | undefined {
  return snapshot?.resources?.find((row) => row.resource === resource)?.status;
}

function UsageLine({
  label,
  used,
  limit,
  status,
}: {
  label: string;
  used: number;
  limit: number | null;
  status?: string;
}) {
  const tone =
    status === "AT_LIMIT"
      ? "text-rose-800"
      : status === "NEAR_LIMIT"
        ? "text-amber-900"
        : "text-slate-700";
  const suffix =
    status === "AT_LIMIT" ? " (at limit)" : status === "NEAR_LIMIT" ? " (near limit)" : "";
  return (
    <div className={tone}>
      {label}: {used} / {formatLimit(limit)}
      {suffix}
    </div>
  );
}

const INITIAL_TENANT_ROLES = [
  { code: "TENANT_ADMIN", label: "Tenant administrator (full utility admin)" },
  { code: "TENANT_MEMBER", label: "Tenant member (read-focused)" },
  { code: "CUSTOMER_PORTAL", label: "Customer portal user" },
  { code: "NATIONAL_REPORT_VIEWER", label: "National report viewer" },
] as const;

function GrantTenantMembershipPanel({
  tenant,
  onClose,
  onError,
  onSuccess,
}: {
  tenant: PlatformTenant;
  onClose: () => void;
  onError: (message: string) => void;
  onSuccess: (message: string) => void;
}) {
  const [identityProviderId, setIdentityProviderId] = useState("");
  const [email, setEmail] = useState("");
  const [fullName, setFullName] = useState("");
  const [initialRoleCode, setInitialRoleCode] = useState("TENANT_ADMIN");
  const [submitting, setSubmitting] = useState(false);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    setSubmitting(true);
    try {
      const result = await grantPlatformTenantMembership(tenant.id, {
        identityProviderId: identityProviderId.trim(),
        email: email.trim(),
        fullName: fullName.trim(),
        initialRoleCode,
      });
      onSuccess(
        `Granted ${initialRoleCode} on ${tenant.name} for user ${result.userId}. They can sign in and open /admin, then select this utility.`,
      );
    } catch (e) {
      onError(e instanceof Error ? e.message : "Grant failed");
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <section className="rounded-lg border border-sky-200 bg-sky-50/40 p-4 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-sm font-medium text-slate-900">
          Grant utility access — {tenant.name}{" "}
          <span className="font-mono text-xs text-slate-500">{tenant.code}</span>
        </h2>
        <button type="button" className="text-xs text-sky-700 hover:underline" onClick={onClose}>
          Close
        </button>
      </div>
      <p className="mt-2 text-xs text-slate-600">
        The person must already exist in Keycloak (realm <strong>aquasense</strong>). Copy their user{" "}
        <strong>ID</strong> from Keycloak Admin → Users → user → Details. This links their sign-in to
        this utility and assigns the initial application role.
      </p>
      <form className="mt-4 grid gap-3 sm:grid-cols-2" onSubmit={(e) => void submit(e)}>
        <label className="block text-xs text-slate-600 sm:col-span-2">
          Keycloak user ID (identity provider subject)
          <input
            required
            value={identityProviderId}
            onChange={(e) => setIdentityProviderId(e.target.value)}
            placeholder="e.g. 500a3570-255d-486a-94c6-8947d34c1186"
            className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 font-mono text-sm"
          />
        </label>
        <label className="block text-xs text-slate-600">
          Email
          <input
            required
            type="email"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
          />
        </label>
        <label className="block text-xs text-slate-600">
          Full name
          <input
            required
            maxLength={200}
            value={fullName}
            onChange={(e) => setFullName(e.target.value)}
            className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
          />
        </label>
        <label className="block text-xs text-slate-600 sm:col-span-2">
          Initial role
          <select
            value={initialRoleCode}
            onChange={(e) => setInitialRoleCode(e.target.value)}
            className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
          >
            {INITIAL_TENANT_ROLES.map((role) => (
              <option key={role.code} value={role.code}>
                {role.label}
              </option>
            ))}
          </select>
        </label>
        <div className="sm:col-span-2">
          <button
            type="submit"
            disabled={submitting}
            className="rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
          >
            {submitting ? "Granting…" : "Grant membership"}
          </button>
        </div>
      </form>
    </section>
  );
}

function TenantWorkloadPanel({
  tenant,
  onClose,
  onError,
}: {
  tenant: PlatformTenant;
  onClose: () => void;
  onError: (message: string) => void;
}) {
  const [snapshot, setSnapshot] = useState<TenantWorkloadSnapshot | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [limits, setLimits] = useState<TenantWorkloadLimits>({
    maxCustomers: null,
    maxServiceConnections: null,
    maxDevices: null,
    maxTenantMemberships: null,
  });

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    void getPlatformTenantWorkload(tenant.id)
      .then((data) => {
        if (!cancelled) {
          setSnapshot(data);
          setLimits(data.limits);
        }
      })
      .catch((e) => onError(e instanceof Error ? e.message : "Failed to load workload"))
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });
    return () => {
      cancelled = true;
    };
  }, [tenant.id, onError]);

  async function saveQuotas() {
    setSaving(true);
    try {
      const updated = await updatePlatformTenantQuotas(tenant.id, limits);
      setLimits(updated);
      const fresh = await getPlatformTenantWorkload(tenant.id);
      setSnapshot(fresh);
    } catch (e) {
      onError(e instanceof Error ? e.message : "Failed to save quotas");
    } finally {
      setSaving(false);
    }
  }

  const usage = snapshot?.usage;

  return (
    <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="text-sm font-medium text-slate-900">
          Workload quotas — {tenant.name}{" "}
          <span className="font-mono text-xs text-slate-500">{tenant.code}</span>
        </h2>
        <button type="button" className="text-xs text-sky-700 hover:underline" onClick={onClose}>
          Close
        </button>
      </div>
      {loading ? (
        <p className="mt-3 text-sm text-slate-500">Loading usage…</p>
      ) : usage ? (
        <dl className="mt-3 grid gap-2 text-xs text-slate-700 sm:grid-cols-2">
          <UsageLine
            label="Customers"
            used={usage.customers}
            limit={limits.maxCustomers}
            status={resourceStatus(snapshot, "customers")}
          />
          <UsageLine
            label="Connections"
            used={usage.serviceConnections}
            limit={limits.maxServiceConnections}
            status={resourceStatus(snapshot, "serviceConnections")}
          />
          <UsageLine
            label="Devices"
            used={usage.devices}
            limit={limits.maxDevices}
            status={resourceStatus(snapshot, "devices")}
          />
          <UsageLine
            label="Memberships"
            used={usage.tenantMemberships}
            limit={limits.maxTenantMemberships}
            status={resourceStatus(snapshot, "tenantMemberships")}
          />
        </dl>
      ) : null}
      <form
        className="mt-4 grid gap-3 sm:grid-cols-2"
        onSubmit={(e) => {
          e.preventDefault();
          void saveQuotas();
        }}
      >
        <QuotaField
          label="Max customers"
          value={limits.maxCustomers}
          onChange={(v) => setLimits((prev) => ({ ...prev, maxCustomers: v }))}
        />
        <QuotaField
          label="Max service connections"
          value={limits.maxServiceConnections}
          onChange={(v) => setLimits((prev) => ({ ...prev, maxServiceConnections: v }))}
        />
        <QuotaField
          label="Max devices"
          value={limits.maxDevices}
          onChange={(v) => setLimits((prev) => ({ ...prev, maxDevices: v }))}
        />
        <QuotaField
          label="Max memberships"
          value={limits.maxTenantMemberships}
          onChange={(v) => setLimits((prev) => ({ ...prev, maxTenantMemberships: v }))}
        />
        <p className="sm:col-span-2 text-xs text-slate-500">
          Leave a field blank for unlimited. Limits apply on create; tenant admins cannot change quotas
          from tenant settings.
        </p>
        <div className="sm:col-span-2">
          <button
            type="submit"
            disabled={saving}
            className="rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
          >
            {saving ? "Saving…" : "Save quotas"}
          </button>
        </div>
      </form>
    </section>
  );
}

function QuotaField({
  label,
  value,
  onChange,
}: {
  label: string;
  value: number | null;
  onChange: (value: number | null) => void;
}) {
  return (
    <label className="block text-xs text-slate-600">
      {label}
      <input
        type="number"
        min={0}
        value={value === null ? "" : value}
        onChange={(e) => {
          const raw = e.target.value.trim();
          onChange(raw === "" ? null : Number(raw));
        }}
        className="mt-1 w-full rounded-md border border-slate-200 px-2 py-1.5 text-sm"
      />
    </label>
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