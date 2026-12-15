"use client";

import { getInvoice, type InvoiceDetail } from "@/lib/api/billing";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function InvoiceDetailPage() {
  const params = useParams();
  const invoiceId = typeof params.invoiceId === "string" ? params.invoiceId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [invoice, setInvoice] = useState<InvoiceDetail | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !invoiceId) {
      return;
    }
    void getInvoice(id, invoiceId)
      .then(setInvoice)
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load invoice"),
      );
  }, [invoiceId]);

  return (
    <div className="space-y-6">
      <Link href="/admin/billing" className="text-sm text-sky-700 hover:underline">
        ← Billing
      </Link>
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {invoice ? (
        <>
          <div>
            <h1 className="text-2xl font-semibold text-slate-900">{invoice.invoiceNumber}</h1>
            <p className="text-sm text-slate-600">
              {invoice.status} · {invoice.totalAmount} {invoice.currencyCode}
            </p>
          </div>
          <section className="rounded-md border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
            <p>
              <span className="font-medium">Period:</span>{" "}
              <span className="font-mono text-xs">{invoice.billingPeriodId}</span>
            </p>
            <p>
              <span className="font-medium">Connection:</span>{" "}
              <Link
                href={`/admin/connections/${invoice.serviceConnectionId}`}
                className="font-mono text-xs text-sky-800 hover:underline"
              >
                {invoice.serviceConnectionId}
              </Link>
            </p>
            <p>
              <span className="font-medium">Tariff:</span> {invoice.tariffName} ({invoice.tariffCode})
            </p>
            <p>
              <span className="font-medium">Billable consumption:</span> {invoice.billableConsumption}{" "}
              {invoice.consumptionUnit ?? ""}
            </p>
            <p>
              <span className="font-medium">Measurement window:</span> {invoice.measuredFrom} →{" "}
              {invoice.measuredTo}
            </p>
          </section>
          <section>
            <h2 className="text-lg font-medium text-slate-800">Line items</h2>
            <table className="mt-2 w-full border-collapse text-sm">
              <thead>
                <tr className="border-b border-slate-200 text-left text-slate-600">
                  <th className="py-2 pr-2">#</th>
                  <th className="py-2 pr-2">Description</th>
                  <th className="py-2 pr-2">Amount</th>
                </tr>
              </thead>
              <tbody>
                {invoice.items.map((item) => (
                  <tr key={item.id} className="border-b border-slate-100">
                    <td className="py-2 pr-2">{item.lineNumber}</td>
                    <td className="py-2 pr-2">{item.description}</td>
                    <td className="py-2 pr-2">{item.amount}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        </>
      ) : null}
    </div>
  );
}