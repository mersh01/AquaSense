"use client";

import { listCustomerAccounts, type CustomerAccount } from "@/lib/api/customers";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function CustomerDetailPage() {
  const params = useParams();
  const customerId = typeof params.customerId === "string" ? params.customerId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [accounts, setAccounts] = useState<CustomerAccount[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !customerId) {
      return;
    }
    void listCustomerAccounts(id, customerId)
      .then(setAccounts)
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [customerId]);

  return (
    <div className="space-y-4">
      <Link href="/admin/customers" className="text-sm text-sky-700 hover:underline">
        ← Customers
      </Link>
      <h1 className="text-xl font-semibold text-slate-900">Customer accounts</h1>
      <p className="font-mono text-xs text-slate-500">{customerId}</p>
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header.</p>
      ) : null}
      {accounts.length > 0 ? (
        <table className="w-full border-collapse text-sm">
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
        <p className="text-sm text-slate-500">No accounts found.</p>
      ) : null}
    </div>
  );
}