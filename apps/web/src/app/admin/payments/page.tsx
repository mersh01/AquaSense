"use client";

import { listPayments, type PaymentSummary } from "@/lib/api/payments";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useEffect, useState } from "react";

export default function PaymentsPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [payments, setPayments] = useState<PaymentSummary[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id) {
      return;
    }
    void Promise.all([
      listPayments(id),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(([page, permissions]) => {
        setPayments(page.content);
        if (permissions !== null) {
          setVisible(hasPermission(permissions.permissionCodes, Permission.paymentRead));
        }
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load payments"),
      );
  }, []);

  if (!visible) {
    return <p className="text-sm text-slate-600">You do not have permission to view payments.</p>;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Payments</h1>
        <p className="text-sm text-slate-600">
          Verified manual payments for the selected tenant. Record new payments from an invoice
          detail page.
        </p>
      </div>
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      <table className="w-full border-collapse text-sm">
        <thead>
          <tr className="border-b border-slate-200 text-left text-slate-600">
            <th className="py-2 pr-2">Reference</th>
            <th className="py-2 pr-2">Amount</th>
            <th className="py-2 pr-2">Unapplied</th>
            <th className="py-2 pr-2">Status</th>
            <th className="py-2 pr-2">Customer</th>
            <th className="py-2 pr-2">Received</th>
          </tr>
        </thead>
        <tbody>
          {payments.map((row) => (
            <tr key={row.id} className="border-b border-slate-100">
              <td className="py-2 pr-2">
                <Link
                  href={`/admin/payments/${row.id}`}
                  className="font-mono text-xs text-sky-800 hover:underline"
                >
                  {row.providerReference}
                </Link>
              </td>
              <td className="py-2 pr-2">
                {row.amount} {row.currencyCode}
              </td>
              <td className="py-2 pr-2">
                {row.unappliedAmount} {row.currencyCode}
              </td>
              <td className="py-2 pr-2">{row.status}</td>
              <td className="py-2 pr-2">
                <Link href={`/admin/customers`} className="font-mono text-xs text-sky-800 hover:underline">
                  {row.customerId}
                </Link>
              </td>
              <td className="py-2 pr-2 text-xs text-slate-500">{row.receivedAt}</td>
            </tr>
          ))}
        </tbody>
      </table>
      {tenantId && payments.length === 0 && !error ? (
        <p className="text-sm text-slate-500">No payments recorded yet.</p>
      ) : null}
      <Link href="/admin/billing" className="text-sm text-sky-700 hover:underline">
        ← Billing
      </Link>
    </div>
  );
}