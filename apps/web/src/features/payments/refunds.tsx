"use client";

import { DataTable, DynamicForm, StatusBadge } from "@/components/shared";
import { cents, isPositive, money } from "@/features/billing/decimal";
import { useFinancialAction } from "@/features/billing/financial-action";
import {
  approvePaymentRefund, refundPayment, rejectPaymentRefund, type PaymentDetail, type PaymentRefund,
} from "@/lib/api/payments";
import { useState } from "react";
import { z } from "zod";

type Props = { tenantId: string; payment: PaymentDetail; canRefund: boolean; canApprove: boolean };

export function Refunds({ tenantId, payment, canRefund, canApprove }: Props) {
  const action = useFinancialAction(tenantId);
  const [source, setSource] = useState("");
  const sources = payment.allocations.map((row) => {
    const reversed = payment.refunds.filter((refund) => ["PENDING", "COMPLETED"].includes(refund.status))
      .flatMap((refund) => refund.allocations)
      .filter((allocation) => allocation.invoiceId === row.invoiceId)
      .reduce((sum, allocation) => sum + cents(allocation.reversedAmount), BigInt(0));
    return {
      invoiceId: row.invoiceId,
      invoiceNumber: row.invoiceNumber,
      remaining: cents(row.allocatedAmount) - reversed,
    };
  }).filter((row) => row.remaining > 0);
  const invoiceLabel = (invoiceId: string, invoiceNumber?: string | null) =>
    invoiceNumber
      ?? payment.allocations.find((row) => row.invoiceId === invoiceId)?.invoiceNumber
      ?? invoiceId;
  const unapplied = isPositive(payment.unappliedAmount);
  const allocation = sources.find((row) => row.invoiceId === source) ?? (unapplied ? undefined : sources[0]);
  const schema = z.object({
    refundAmount: money,
    reversedAmount: allocation ? money : z.string().optional(),
    refundReason: z.string().trim().min(1).max(500),
  }).superRefine(({ refundAmount, reversedAmount }, ctx) => {
    if (!money.safeParse(refundAmount).success || (allocation && !money.safeParse(reversedAmount).success)) return;
    const reverse = allocation ? cents(reversedAmount!) : BigInt(0);
    if (allocation && (reverse > allocation.remaining || reverse > cents(refundAmount))) {
      ctx.addIssue({ code: "custom", path: ["reversedAmount"], message: "Reversal exceeds the remaining allocation or refund total." });
    }
    if (cents(refundAmount) - reverse > cents(payment.unappliedAmount)) {
      ctx.addIssue({ code: "custom", path: ["refundAmount"], message: "Refund exceeds available unapplied funds plus reversal." });
    }
  });
  function review(refund: PaymentRefund, decision: "approve" | "reject") {
    action.confirm({
      decision, title: decision === "approve" ? "Approve refund?" : "Reject refund?",
      description: `${payment.providerReference} · ${refund.amount} ${payment.currencyCode} · ${refund.reason}`,
      execute: async (reason) => {
        if (decision === "approve") {
          await approvePaymentRefund(tenantId, payment.id, refund.id);
          return "Refund approved.";
        }
        await rejectPaymentRefund(tenantId, payment.id, refund.id, reason);
        return "Refund rejected.";
      },
    });
  }
  if (!canRefund && !payment.refunds.length) return null;
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Refunds</h2>
      {action.feedback}
      <DataTable data={payment.refunds} searchable={false} emptyMessage="No refund requests." columns={[
        { accessorKey: "requestedAt", header: "Requested" },
        { accessorKey: "amount", header: `Amount (${payment.currencyCode})`, enableSorting: false },
        { accessorKey: "reason", header: "Reason" },
        { id: "reversals", header: "Reversals", cell: ({ row }) => row.original.allocations.map((item) =>
          <p key={item.invoiceId}>{item.reversedAmount} · {invoiceLabel(item.invoiceId, item.invoiceNumber)}</p>) },
        { accessorKey: "status", header: "Status", cell: ({ row }) =>
          <><StatusBadge status={row.original.status} /> {row.original.rejectionReason}</> },
        { id: "actions", header: "", cell: ({ row }) => canApprove && row.original.status === "PENDING" &&
          <div className="flex gap-2">
            <button className="control" onClick={() => review(row.original, "approve")}>Approve</button>
            <button className="control text-rose-700" onClick={() => review(row.original, "reject")}>Reject</button>
          </div> },
      ]} />
      {canRefund && (unapplied || allocation) && <>
        <label className="block text-sm">Refund source
          <select className="control mt-1 w-full" value={allocation?.invoiceId ?? ""} onChange={(event) => setSource(event.target.value)}>
            {unapplied && <option value="">Unapplied balance only · {payment.unappliedAmount} {payment.currencyCode}</option>}
            {sources.map((row) => <option key={row.invoiceId} value={row.invoiceId}>Reverse invoice allocation · {invoiceLabel(row.invoiceId, row.invoiceNumber)}</option>)}
          </select>
        </label>
        <DynamicForm key={`${action.revision}-${allocation?.invoiceId}`} schema={schema} busy={action.busy}
          fields={[
            ...(allocation ? [{ name: "reversedAmount", label: "Reversed allocation amount", type: "text" }] as const : []),
            { name: "refundAmount", label: "Total refund amount", type: "text",
              description: allocation ? "Any amount above the reversal comes from unapplied funds." : undefined },
            { name: "refundReason", label: "Refund reason", type: "textarea", colSpan: 2 },
          ]} submitLabel="Request refund" onSubmit={({ refundAmount, refundReason, reversedAmount }) => {
            const input = {
              amount: refundAmount, reason: refundReason, idempotencyKey: crypto.randomUUID(),
              allocations: allocation && reversedAmount ? [{ invoiceId: allocation.invoiceId, reversedAmount }] : [],
            };
            action.confirm({
              title: "Request refund?", destructive: true,
              description: `${payment.providerReference} · ${refundAmount} ${payment.currencyCode}. ${allocation ?
                `Reverse ${reversedAmount} on ${invoiceLabel(allocation.invoiceId, allocation.invoiceNumber)}.` : "From unapplied balance."} ${refundReason}`,
              execute: async () => {
                const result = await refundPayment(tenantId, payment.id, input);
                const refund = result.refunds.find((row) => !payment.refunds.some((prior) => prior.id === row.id));
                return `Refund request: ${refund?.status ?? "submitted"}.`;
              },
            });
          }} />
      </>}
    </section>
  );
}
