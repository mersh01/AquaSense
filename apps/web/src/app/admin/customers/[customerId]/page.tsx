"use client";

import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import {
  getCustomer,
  listAccountOwnershipHistory,
  listCustomerAccounts,
  listCustomers,
  transferAccountOwnership,
  updateCustomerAccountBillingClass,
  type AccountOwnershipPeriod,
  type Customer,
  type CustomerAccount,
} from "@/lib/api/customers";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function CustomerDetailPage() {
  const params = useParams();
  const customerId = typeof params.customerId === "string" ? params.customerId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [customer, setCustomer] = useState<Customer | null>(null);
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [connections, setConnections] = useState<ServiceConnection[]>([]);
  const [canUpdateCustomer, setCanUpdateCustomer] = useState(false);
  const [canTransferAccount, setCanTransferAccount] = useState(false);
  const [transferAccountId, setTransferAccountId] = useState("");
  const [targetCustomerId, setTargetCustomerId] = useState("");
  const [customerSearch, setCustomerSearch] = useState("");
  const [customerSearchHits, setCustomerSearchHits] = useState<Customer[]>([]);
  const [transferEffectiveFrom, setTransferEffectiveFrom] = useState("2027-01-01");
  const [transferReason, setTransferReason] = useState("");
  const [ownershipHistory, setOwnershipHistory] = useState<AccountOwnershipPeriod[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !customerId) {
      return;
    }
    setError(null);
    void Promise.all([
      getCustomer(id, customerId),
      listCustomerAccounts(id, customerId),
      listConnections(id, 0, 50, { customerId }),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(([cust, accts, connPage, permissions]) => {
        setCustomer(cust);
        setAccounts(accts);
        setConnections(connPage.content);
        const codes = permissions?.permissionCodes ?? [];
        setCanUpdateCustomer(
          permissions === null || hasPermission(codes, Permission.customerUpdate),
        );
        setCanTransferAccount(
          permissions === null || hasPermission(codes, Permission.customerAccountTransfer),
        );
        if (accts.length > 0) {
          setTransferAccountId((current) => current || accts[0]?.id || "");
        }
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [customerId]);

  useEffect(() => {
    if (!tenantId || !transferAccountId || !canTransferAccount) {
      setOwnershipHistory([]);
      return;
    }
    void listAccountOwnershipHistory(tenantId, transferAccountId)
      .then(setOwnershipHistory)
      .catch(() => setOwnershipHistory([]));
  }, [tenantId, transferAccountId, canTransferAccount]);

  return (
    <div className="space-y-6">
      <Link href="/admin/customers" className="text-sm text-sky-700 hover:underline">
        ← Customers
      </Link>
      {customer ? (
        <div>
          <h1 className="text-xl font-semibold text-slate-900">{customer.fullName}</h1>
          <p className="text-sm text-slate-600">
            {customer.customerNumber} · {customer.status}
          </p>
        </div>
      ) : (
        <h1 className="text-xl font-semibold text-slate-900">Customer</h1>
      )}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header.</p>
      ) : null}

      <section>
        <h2 className="text-lg font-medium text-slate-800">Accounts</h2>
        {accounts.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Account number</th>
                <th className="py-2">Type</th>
                <th className="py-2">Status</th>
                <th className="py-2">Billing class</th>
              </tr>
            </thead>
            <tbody>
              {accounts.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{row.accountNumber}</td>
                  <td className="py-2">{row.accountType}</td>
                  <td className="py-2">{row.status}</td>
                  <td className="py-2">
                    {canUpdateCustomer && tenantId ? (
                      <input
                        type="text"
                        className="w-36 rounded border border-slate-300 px-2 py-0.5 text-xs"
                        defaultValue={row.billingCustomerClass ?? ""}
                        placeholder="e.g. RESIDENTIAL"
                        onBlur={(event) => {
                          const value = event.target.value.trim();
                          if (value === (row.billingCustomerClass ?? "")) {
                            return;
                          }
                          void updateCustomerAccountBillingClass(
                            tenantId,
                            customerId,
                            row.id,
                            value,
                          )
                            .then((updated) => {
                              setAccounts((prev) =>
                                prev.map((a) => (a.id === updated.id ? updated : a)),
                              );
                              setError(null);
                            })
                            .catch((err) =>
                              setError(
                                err instanceof Error ? err.message : "Billing class update failed",
                              ),
                            );
                        }}
                      />
                    ) : (
                      (row.billingCustomerClass ?? "—")
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No accounts.</p>
        ) : null}
      </section>

      {tenantId && canTransferAccount && accounts.length > 0 ? (
        <section className="space-y-3 rounded-lg border border-slate-200 bg-slate-50 p-4 text-sm">
          <h2 className="text-lg font-medium text-slate-800">Account ownership transfer</h2>
          <p className="text-xs text-slate-600">
            Moves the account (and linked connections) to another customer with an effective date.
            Issued invoices keep their original customer references.
          </p>
          <div className="flex flex-wrap items-end gap-2">
            <label className="flex flex-col gap-1">
              Account
              <select
                className="rounded border border-slate-300 px-2 py-1"
                value={transferAccountId}
                onChange={(e) => setTransferAccountId(e.target.value)}
              >
                {accounts.map((a) => (
                  <option key={a.id} value={a.id}>
                    {a.accountNumber} ({a.status})
                  </option>
                ))}
              </select>
            </label>
            <label className="flex flex-col gap-1">
              Search target customer
              <input
                className="w-48 rounded border border-slate-300 px-2 py-1"
                value={customerSearch}
                onChange={(e) => setCustomerSearch(e.target.value)}
                placeholder="Name or number"
              />
            </label>
            <button
              type="button"
              className="rounded border border-slate-300 bg-white px-2 py-1 hover:bg-slate-100"
              onClick={() => {
                if (!tenantId || !customerSearch.trim()) {
                  return;
                }
                void listCustomers(tenantId, 0, 10, customerSearch.trim())
                  .then((page) => setCustomerSearchHits(page.content))
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Customer search failed"),
                  );
              }}
            >
              Search
            </button>
            <label className="flex flex-col gap-1">
              Target customer ID
              <input
                className="w-72 font-mono text-xs rounded border border-slate-300 px-2 py-1"
                value={targetCustomerId}
                onChange={(e) => setTargetCustomerId(e.target.value)}
                placeholder="UUID from search"
              />
            </label>
            <label className="flex flex-col gap-1">
              Effective from (UTC date)
              <input
                type="date"
                className="rounded border border-slate-300 px-2 py-1"
                value={transferEffectiveFrom}
                onChange={(e) => setTransferEffectiveFrom(e.target.value)}
              />
            </label>
            <label className="flex flex-col gap-1">
              Reason
              <input
                className="w-48 rounded border border-slate-300 px-2 py-1"
                value={transferReason}
                onChange={(e) => setTransferReason(e.target.value)}
              />
            </label>
            <button
              type="button"
              className="rounded bg-sky-700 px-3 py-1.5 text-white hover:bg-sky-800"
              onClick={() => {
                if (!targetCustomerId.trim() || !transferAccountId) {
                  setError("Select an account and target customer");
                  return;
                }
                const effectiveFrom = `${transferEffectiveFrom}T00:00:00Z`;
                void transferAccountOwnership(tenantId, customerId, transferAccountId, {
                  targetCustomerId: targetCustomerId.trim(),
                  effectiveFrom,
                  reason: transferReason,
                })
                  .then(() => Promise.all([
                    listCustomerAccounts(tenantId, customerId),
                    listAccountOwnershipHistory(tenantId, transferAccountId),
                    listConnections(tenantId, 0, 50, { customerId }),
                  ]))
                  .then(([accts, hist, connPage]) => {
                    setAccounts(accts);
                    setOwnershipHistory(hist);
                    setConnections(connPage.content);
                    setError(null);
                    setTransferReason("");
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Ownership transfer failed"),
                  );
              }}
            >
              Transfer ownership
            </button>
          </div>
          {customerSearchHits.length > 0 ? (
            <ul className="mt-1 space-y-1 text-xs text-slate-700">
              {customerSearchHits.map((c) => (
                <li key={c.id}>
                  <button
                    type="button"
                    className="text-sky-800 hover:underline"
                    onClick={() => {
                      setTargetCustomerId(c.id);
                      setCustomerSearchHits([]);
                    }}
                  >
                    {c.fullName} ({c.customerNumber})
                  </button>
                  <span className="ml-2 font-mono text-slate-500">{c.id}</span>
                </li>
              ))}
            </ul>
          ) : null}
          {ownershipHistory.length > 0 ? (
            <h3 className="pt-2 text-sm font-medium text-slate-800">Ownership history (selected account)</h3>
          ) : null}
          {ownershipHistory.length > 0 ? (
            <table className="w-full border-collapse text-xs">
              <thead>
                <tr className="border-b text-left text-slate-600">
                  <th className="py-1">Customer ID</th>
                  <th className="py-1">From</th>
                  <th className="py-1">Until</th>
                  <th className="py-1">Reason</th>
                </tr>
              </thead>
              <tbody>
                {ownershipHistory.map((row) => (
                  <tr key={row.id} className="border-b border-slate-100">
                    <td className="py-1 font-mono">{row.customerId}</td>
                    <td className="py-1">{row.effectiveFrom}</td>
                    <td className="py-1">{row.effectiveUntil ?? "—"}</td>
                    <td className="py-1">{row.transferReason ?? "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          ) : null}
        </section>
      ) : null}

      <section>
        <h2 className="text-lg font-medium text-slate-800">Service connections</h2>
        {connections.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Number</th>
                <th className="py-2">Type</th>
                <th className="py-2">Status</th>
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
                  <td className="py-2">{row.serviceType}</td>
                  <td className="py-2">{row.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">
            No connections for this customer. Register one from{" "}
            <Link href="/admin/connections" className="text-sky-700 hover:underline">
              Connections
            </Link>
            .
          </p>
        ) : null}
      </section>
    </div>
  );
}