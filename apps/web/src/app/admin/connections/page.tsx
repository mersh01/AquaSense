"use client";

import {
  approveConnectionStatusChangeRequest,
  rejectConnectionStatusChangeRequest,
  createConnection,
  fetchConnectionStatusHistory,
  listConnections,
  listPendingConnectionStatusChangeRequests,
  updateConnectionStatus,
  type ConnectionStatusChangeRequest,
  type ConnectionStatusHistory,
  type ServiceConnection,
} from "@/lib/api/connections";
import {
  listCustomerAccounts,
  listCustomers,
  type Customer,
  type CustomerAccount,
} from "@/lib/api/customers";
import { listOrganizationUnits, type OrganizationUnit } from "@/lib/api/organization";
import { OrganizationSelector } from "@/components/organization/organization-selector";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

function parseOptionalCoordinate(raw: string): number | undefined {
  const trimmed = raw.trim();
  if (!trimmed) {
    return undefined;
  }
  const value = Number.parseFloat(trimmed);
  return Number.isNaN(value) ? undefined : value;
}

export default function ConnectionsAdminPage() {
  const tenantId = useActiveTenantId();
  const [connections, setConnections] = useState<ServiceConnection[]>([]);
  const [canCreate, setCanCreate] = useState(false);
  const [canUpdate, setCanUpdate] = useState(false);
  const [canApproveStatus, setCanApproveStatus] = useState(false);
  const [pendingStatusChanges, setPendingStatusChanges] = useState<
    ConnectionStatusChangeRequest[]
  >([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [history, setHistory] = useState<ConnectionStatusHistory[]>([]);

  const [customerId, setCustomerId] = useState("");
  const [accountId, setAccountId] = useState("");
  const [orgUnitId, setOrgUnitId] = useState("");
  const [connectionNumber, setConnectionNumber] = useState("");
  const [serviceAddress, setServiceAddress] = useState("");
  const [serviceLatitude, setServiceLatitude] = useState("");
  const [serviceLongitude, setServiceLongitude] = useState("");
  const [orgUnits, setOrgUnits] = useState<OrganizationUnit[]>([]);
  const [customerOptions, setCustomerOptions] = useState<Customer[]>([]);
  const [accountOptions, setAccountOptions] = useState<CustomerAccount[]>([]);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const [page, permissions] = await Promise.all([
        listConnections(activeTenantId),
        fetchCurrentUserPermissions(activeTenantId).catch(() => null),
      ]);
      setConnections(page.content);
      const codes = permissions?.permissionCodes ?? [];
      const approveStatus =
        permissions === null || hasPermission(codes, Permission.connectionStatusApprove);
      setCanCreate(
        permissions === null || hasPermission(codes, Permission.connectionCreate),
      );
      setCanUpdate(
        permissions === null || hasPermission(codes, Permission.connectionUpdate),
      );
      setCanApproveStatus(approveStatus);
      if (approveStatus) {
        try {
          setPendingStatusChanges(
            await listPendingConnectionStatusChangeRequests(activeTenantId),
          );
        } catch {
          setPendingStatusChanges([]);
        }
      } else {
        setPendingStatusChanges([]);
      }
    } catch (loadError) {
      setConnections([]);
      setError(loadError instanceof Error ? loadError.message : "Failed to load");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (tenantId) {
      void load(tenantId);
    }
  }, [load, tenantId]);

  useEffect(() => {
    if (!tenantId || !canCreate) {
      setOrgUnits([]);
      setCustomerOptions([]);
      return;
    }
    void listOrganizationUnits(tenantId)
      .then(setOrgUnits)
      .catch(() => setOrgUnits([]));
    void listCustomers(tenantId, 0, 50)
      .then((page) => setCustomerOptions(page.content))
      .catch(() => setCustomerOptions([]));
  }, [tenantId, canCreate]);

  useEffect(() => {
    if (!tenantId || !customerId) {
      setAccountOptions([]);
      setAccountId("");
      return;
    }
    void listCustomerAccounts(tenantId, customerId)
      .then((accounts) => {
        setAccountOptions(accounts);
        if (accounts.length === 1) {
          setAccountId(accounts[0].id);
        }
      })
      .catch(() => setAccountOptions([]));
  }, [tenantId, customerId]);

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-semibold text-slate-900">Service connections</h1>
      <p className="text-sm text-slate-600">
        Register a connection with customer, account, and org unit. Optional service address and
        coordinates trigger GIS map sync when both latitude and longitude are set; you can also add
        location later on the connection detail page.
      </p>
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header.</p>
      ) : null}
      {canApproveStatus && pendingStatusChanges.length > 0 ? (
        <section className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm">
          <h2 className="font-medium text-amber-900">Pending connection status changes</h2>
          <ul className="mt-2 space-y-2">
            {pendingStatusChanges.map((req) => (
              <li key={req.id} className="flex flex-wrap items-center gap-2 text-amber-950">
                <Link
                  href={`/admin/connections/${req.connectionId}`}
                  className="font-mono text-xs text-sky-800 hover:underline"
                >
                  {req.connectionId.slice(0, 8)}…
                </Link>
                <span>
                  {req.fromStatus} → {req.toStatus}
                </span>
                {req.notes ? <span className="text-xs text-amber-800">({req.notes})</span> : null}
                {tenantId ? (
                  <button
                    type="button"
                    className="rounded bg-amber-800 px-2 py-0.5 text-xs font-medium text-white hover:bg-amber-900"
                    onClick={() => {
                      void approveConnectionStatusChangeRequest(tenantId, req.connectionId, req.id)
                        .then(() => load(tenantId))
                        .catch((err) =>
                          setError(err instanceof Error ? err.message : "Approve failed"),
                        );
                    }}
                  >
                    Approve
                  </button>
                ) : null}
                {tenantId ? (
                  <button
                    type="button"
                    className="rounded border border-amber-900 px-2 py-0.5 text-xs font-medium text-amber-950 hover:bg-amber-100"
                    onClick={() => {
                      const reason = window.prompt("Rejection reason (required):");
                      if (!reason?.trim()) {
                        return;
                      }
                      void rejectConnectionStatusChangeRequest(
                        tenantId,
                        req.connectionId,
                        req.id,
                        reason.trim(),
                      )
                        .then(() => load(tenantId))
                        .catch((err) =>
                          setError(err instanceof Error ? err.message : "Reject failed"),
                        );
                    }}
                  >
                    Reject
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      {tenantId && canCreate ? (
        <form
          className="grid gap-2 rounded-lg border border-slate-200 bg-white p-4 text-sm sm:grid-cols-2"
          onSubmit={(event) => {
            event.preventDefault();
            void (async () => {
              const lat = parseOptionalCoordinate(serviceLatitude);
              const lon = parseOptionalCoordinate(serviceLongitude);
              if (
                (serviceLatitude.trim() && lat === undefined) ||
                (serviceLongitude.trim() && lon === undefined)
              ) {
                setError("Latitude and longitude must be valid numbers when provided");
                return;
              }
              if ((lat === undefined) !== (lon === undefined)) {
                setError("Provide both latitude and longitude, or leave both empty");
                return;
              }
              try {
                await createConnection(tenantId, {
                  customerId,
                  accountId,
                  organizationUnitId: orgUnitId,
                  connectionNumber,
                  serviceType: "POTABLE_WATER",
                  serviceAddress: serviceAddress.trim() || undefined,
                  serviceLatitude: lat,
                  serviceLongitude: lon,
                  serviceLocationSource: lat !== undefined ? "REGISTRATION" : undefined,
                });
                setConnectionNumber("");
                setServiceAddress("");
                setServiceLatitude("");
                setServiceLongitude("");
                await load(tenantId);
              } catch (submitError) {
                setError(
                  submitError instanceof Error ? submitError.message : "Create failed",
                );
              }
            })();
          }}
        >
          <button
            type="button"
            className="rounded border border-slate-300 px-2 py-1 sm:col-span-2"
            onClick={() => {
              void (async () => {
                try {
                  const customers = await listCustomers(tenantId);
                  const first = customers.content[0];
                  if (!first) {
                    setError("Register a customer first");
                    return;
                  }
                  setCustomerId(first.id);
                  const accounts = await listCustomerAccounts(tenantId, first.id);
                  if (accounts[0]) {
                    setAccountId(accounts[0].id);
                  }
                  const units = await listOrganizationUnits(tenantId);
                  if (units[0]) {
                    setOrgUnitId(units[0].id);
                  }
                } catch (pickError) {
                  setError(pickError instanceof Error ? pickError.message : "Pick failed");
                }
              })();
            }}
          >
            Fill from first customer / org unit (dev helper)
          </button>
          <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
            Customer
            {customerOptions.length > 0 ? (
              <select
                className="rounded border border-slate-300 px-2 py-1.5"
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
                required
              >
                <option value="">— Select customer —</option>
                {customerOptions.map((customer) => (
                  <option key={customer.id} value={customer.id}>
                    {customer.customerNumber} — {customer.fullName}
                  </option>
                ))}
              </select>
            ) : (
              <input
                className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
                placeholder="Customer UUID"
                value={customerId}
                onChange={(e) => setCustomerId(e.target.value)}
                required
              />
            )}
          </label>
          <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
            Account
            {accountOptions.length > 0 ? (
              <select
                className="rounded border border-slate-300 px-2 py-1.5"
                value={accountId}
                onChange={(e) => setAccountId(e.target.value)}
                required
              >
                <option value="">— Select account —</option>
                {accountOptions.map((account) => (
                  <option key={account.id} value={account.id}>
                    {account.accountNumber}
                  </option>
                ))}
              </select>
            ) : (
              <input
                className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
                placeholder="Account UUID"
                value={accountId}
                onChange={(e) => setAccountId(e.target.value)}
                required
              />
            )}
          </label>
          <label className="flex flex-col gap-1 text-xs font-medium text-slate-700 sm:col-span-2">
            Organization unit
            {orgUnits.length > 0 ? (
              <OrganizationSelector
                units={orgUnits}
                value={orgUnitId || null}
                onChange={(id) => setOrgUnitId(id ?? "")}
                allowEmpty
                emptyLabel="— Select org unit —"
              />
            ) : (
              <input
                className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
                placeholder="Organization unit UUID"
                value={orgUnitId}
                onChange={(e) => setOrgUnitId(e.target.value)}
                required
              />
            )}
          </label>
          <input
            className="rounded border border-slate-300 px-2 py-1 sm:col-span-2"
            placeholder="Connection number"
            value={connectionNumber}
            onChange={(e) => setConnectionNumber(e.target.value)}
            required
          />
          <input
            className="rounded border border-slate-300 px-2 py-1 sm:col-span-2"
            placeholder="Service address (optional)"
            value={serviceAddress}
            onChange={(e) => setServiceAddress(e.target.value)}
          />
          <input
            className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
            placeholder="Latitude (optional)"
            inputMode="decimal"
            value={serviceLatitude}
            onChange={(e) => setServiceLatitude(e.target.value)}
          />
          <input
            className="rounded border border-slate-300 px-2 py-1 font-mono text-xs"
            placeholder="Longitude (optional)"
            inputMode="decimal"
            value={serviceLongitude}
            onChange={(e) => setServiceLongitude(e.target.value)}
          />
          <button
            type="submit"
            className="rounded bg-sky-700 px-3 py-1 text-white sm:col-span-2"
          >
            Register connection
          </button>
        </form>
      ) : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}
      {connections.length > 0 ? (
        <table className="w-full border-collapse text-sm">
          <thead>
            <tr className="border-b text-left text-slate-600">
              <th className="py-2">Number</th>
              <th className="py-2">Status</th>
              <th className="py-2">Location</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody>
            {connections.map((row) => (
              <tr key={row.id} className="border-b border-slate-100">
                <td className="py-2">
                  <Link
                    href={`/admin/connections/${row.id}`}
                    className="text-sky-800 hover:underline"
                  >
                    {row.connectionNumber}
                  </Link>
                </td>
                <td className="py-2">{row.status}</td>
                <td className="py-2 text-slate-600">
                  {row.serviceLatitude != null && row.serviceLongitude != null ? (
                    <span className="font-mono text-xs">
                      {row.serviceLatitude.toFixed(5)}, {row.serviceLongitude.toFixed(5)}
                    </span>
                  ) : (
                    <Link
                      href={`/admin/connections/${row.id}`}
                      className="text-amber-800 hover:underline"
                    >
                      Add on detail →
                    </Link>
                  )}
                </td>
                <td className="py-2 space-x-2">
                  <button
                    type="button"
                    className="text-sky-700 hover:underline"
                    onClick={() => {
                      setSelectedId(row.id);
                      if (tenantId) {
                        void fetchConnectionStatusHistory(tenantId, row.id)
                          .then(setHistory)
                          .catch(() => setHistory([]));
                      }
                    }}
                  >
                    History
                  </button>
                  {tenantId && canUpdate && row.status === "ACTIVE" ? (
                    <button
                      type="button"
                      className="text-amber-700 hover:underline"
                      onClick={() => {
                        void updateConnectionStatus(tenantId, row.id, "SUSPENDED", "Suspended from admin")
                          .then((result) => {
                            if (result.pendingStatusChangeRequest) {
                              setError(
                                `Suspend submitted for approval (${result.pendingStatusChangeRequest.toStatus})`,
                              );
                            } else {
                              setError(null);
                            }
                            return load(tenantId);
                          })
                          .catch((err) =>
                            setError(err instanceof Error ? err.message : "Update failed"),
                          );
                      }}
                    >
                      Suspend
                    </button>
                  ) : null}
                  {tenantId && canUpdate && row.status === "SUSPENDED" ? (
                    <button
                      type="button"
                      className="text-green-700 hover:underline"
                      onClick={() => {
                        void updateConnectionStatus(tenantId, row.id, "ACTIVE", "Reconnected")
                          .then((result) => {
                            if (result.pendingStatusChangeRequest) {
                              setError(
                                `Reconnect submitted for approval (${result.pendingStatusChangeRequest.toStatus})`,
                              );
                            } else {
                              setError(null);
                            }
                            return load(tenantId);
                          })
                          .catch((err) =>
                            setError(err instanceof Error ? err.message : "Update failed"),
                          );
                      }}
                    >
                      Reconnect
                    </button>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : tenantId && !loading ? (
        <p className="text-sm text-slate-500">No service connections yet.</p>
      ) : null}
      {selectedId && history.length > 0 ? (
        <div className="rounded-lg border border-slate-200 bg-white p-4 text-sm">
          <h2 className="font-medium text-slate-800">Status history</h2>
          <ul className="mt-2 space-y-1 text-slate-600">
            {history.map((entry) => (
              <li key={entry.id}>
                {entry.fromStatus ?? "—"} → {entry.toStatus}
                {entry.notes ? ` (${entry.notes})` : ""}
              </li>
            ))}
          </ul>
        </div>
      ) : null}
    </div>
  );
}