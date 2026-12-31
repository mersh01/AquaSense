"use client";

import { CustomerSelect, DynamicForm } from "@/components/shared";
import { amountUpTo, money } from "@/features/billing/decimal";
import { useFinancialAction } from "@/features/billing/financial-action";
import type { InvoiceDetail } from "@/lib/api/billing";
import { recordManualPayment } from "@/lib/api/payments";
import { useState } from "react";
import { z } from "zod";

export function ManualPayment({ tenantId, invoice }: { tenantId: string; invoice?: InvoiceDetail }) {
  const action = useFinancialAction(tenantId);
  const [customerId, setCustomerId] = useState("");
  const schema = z.object({
    providerReference: z.string().trim().min(1).max(200),
    paymentAmount: invoice ? amountUpTo(invoice.balanceDue) : money,
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Record manual payment</h2>
      <p className="text-sm text-slate-600">{invoice ?
        `Apply up to ${invoice.balanceDue} ${invoice.currencyCode} to ${invoice.invoiceNumber}.` :
        "Record in the tenant currency without allocation. Open the payment to allocate it later."}</p>
      {action.feedback}
      {!invoice && <CustomerSelect tenantId={tenantId} value={customerId} onChange={setCustomerId} />}
      <DynamicForm schema={schema} key={action.revision} busy={action.busy} fields={[
        { name: "providerReference", label: "Reference", type: "text" },
        { name: "paymentAmount", label: "Payment amount", type: "text" },
      ]} submitLabel="Record payment" onSubmit={({ providerReference, paymentAmount }) => {
        const selectedCustomer = invoice?.customerId ?? customerId;
        if (!selectedCustomer) {
          throw new Error("Select a customer.");
        }
        const input = {
          customerId: selectedCustomer,
          amount: paymentAmount,
          currencyCode: invoice?.currencyCode,
          providerReference,
          idempotencyKey: crypto.randomUUID(),
          allocations: invoice ? [{ invoiceId: invoice.id, allocatedAmount: paymentAmount }] : [],
        };
        action.confirm({
          title: "Record manual payment?",
          description: `${providerReference} · ${paymentAmount} ${invoice?.currencyCode ?? "(tenant currency)"} for ${invoice?.invoiceNumber ?? "the selected customer"}.`,
          execute: async () => {
            const result = await recordManualPayment(tenantId, input);
            return `Recorded ${result.providerReference} · ${result.amount} ${result.currencyCode}.`;
          },
        });
      }} />
    </section>
  );
}
