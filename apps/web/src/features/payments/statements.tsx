"use client";

import { DataTable, DynamicForm, StatusBadge } from "@/components/shared";
import { money } from "@/features/billing/decimal";
import { useFinancialAction } from "@/features/billing/financial-action";
import { importPaymentStatement, matchPaymentStatementBatch, type StatementBatch } from "@/lib/api/payments";
import Link from "next/link";
import { useState } from "react";
import { z } from "zod";

const lines = z.array(z.object({
  providerReference: z.string().trim().min(1).max(200),
  amount: money,
  transactionAt: z.iso.datetime({ offset: true }),
  currencyCode: z.string().trim().regex(/^[A-Za-z]{3}$/).toUpperCase().optional(),
})).min(1);

export const statementSchema = z.object({
  provider: z.string().trim().min(1).max(100),
  statementReference: z.string().trim().min(1).max(200),
  periodFrom: z.iso.date(),
  periodTo: z.iso.date(),
  lines: z.string().transform((text, ctx) => {
    try {
      const parsed = lines.safeParse(JSON.parse(text));
      if (parsed.success) return parsed.data;
      ctx.addIssue({ code: "custom", message: "Provide lines with references, positive decimal strings, ISO timestamps and optional three-letter currency codes." });
    } catch {
      ctx.addIssue({ code: "custom", message: "Statement lines must be valid JSON." });
    }
    return z.NEVER;
  }),
}).refine((values) => values.periodTo >= values.periodFrom, {
  path: ["periodTo"], message: "Period end cannot precede the start.",
});

export function Statements({ tenantId }: { tenantId: string }) {
  const [batch, setBatch] = useState<StatementBatch>();
  const action = useFinancialAction(tenantId);
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Provider statement reconciliation</h2>
      {action.feedback}
      <DynamicForm schema={statementSchema} key={action.revision} busy={action.busy} fields={[
        { name: "provider", label: "Provider", type: "text" },
        { name: "statementReference", label: "Statement reference", type: "text" },
        { name: "periodFrom", label: "Period start", type: "date" },
        { name: "periodTo", label: "Period end", type: "date" },
        { name: "lines", label: "Statement lines (JSON array)", type: "textarea", colSpan: 2,
          description: "Each line requires providerReference, amount (quoted decimal) and transactionAt (ISO timestamp with timezone). Optional: currencyCode." },
      ]} submitLabel="Import statement" onSubmit={(values) => action.confirm({
        title: "Import statement?",
        description: `${values.provider} · ${values.statementReference} · ${values.periodFrom} – ${values.periodTo} · ${values.lines.length} lines.`,
        execute: async () => {
          const result = await importPaymentStatement(tenantId, values);
          setBatch(result);
          return `Imported statement ${result.statementReference}.`;
        },
      })} />
      {batch && <div className="space-y-3 border-t pt-3 text-sm">
        <div className="flex flex-wrap items-center gap-3">
          <h3 className="font-semibold">{batch.provider} · {batch.statementReference}</h3>
          <StatusBadge status={batch.status} />
          <button className="control" disabled={action.busy} onClick={() => action.confirm({
            title: "Run matching?", description: `Match ${batch.statementReference} against internal ${batch.provider} payments.`,
            execute: async () => {
              const result = await matchPaymentStatementBatch(tenantId, batch.id);
              setBatch(result);
              return `Matching: ${result.status}.`;
            },
          })}>Run matching</button>
        </div>
        <p className="text-slate-600">Matching checks the provider reference, currency and amount. No currency conversion is applied.</p>
        <p>Matched {batch.matchedCount} · discrepancies {batch.discrepancyCount} · unmatched internal {batch.unmatchedInternalCount}</p>
        <DataTable data={batch.lines} searchPlaceholder="Search statement lines" columns={[
          { accessorKey: "providerReference", header: "Reference" },
          { accessorKey: "amount", header: "Amount", enableSorting: false, cell: ({ row }) => `${row.original.amount} ${row.original.currencyCode ?? ""}` },
          { accessorKey: "transactionAt", header: "Transaction" },
          { accessorKey: "matchStatus", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.matchStatus} /> },
          { accessorKey: "discrepancyType", header: "Discrepancy", cell: ({ row }) =>
            row.original.discrepancyType === "CURRENCY_MISMATCH" ? "Currency mismatch" : row.original.discrepancyType },
        ]} />
        {batch.unmatchedInternalPayments.length > 0 && <DataTable data={batch.unmatchedInternalPayments}
          searchPlaceholder="Search unmatched payments" columns={[
            { accessorKey: "providerReference", header: "Unmatched payment", cell: ({ row }) =>
              <Link href={`/admin/payments/${row.original.paymentId}`} className="text-sky-800 underline">{row.original.providerReference}</Link> },
            { accessorKey: "amount", header: "Amount", enableSorting: false, cell: ({ row }) =>
              `${row.original.amount} ${row.original.currencyCode ?? ""}` },
          ]} />}
      </div>}
    </section>
  );
}
