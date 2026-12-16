"use client";

import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import {
  getCustomer,
  listCustomerAccounts,
  type Customer,
  type CustomerAccount,
} from "@/lib/api/customers";
import { getDevTenantId } from "@/lib/dev/tenant-session";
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
    ])
      .then(([cust, accts, connPage]) => {
        setCustomer(cust);
        setAccounts(accts);
        setConnections(connPage.content);
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [customerId]);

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
              </tr>
            </thead>
            <tbody>
              {accounts.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{row.accountNumber}</td>
                  <td className="py-2">{row.accountType}</td>
                  <td className="py-2">{row.status}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No accounts.</p>
        ) : null}
      </section>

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