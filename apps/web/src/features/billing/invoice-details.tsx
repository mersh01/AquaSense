"use client";

import { DataTable, DynamicForm, ErrorAlert, LoadingState, PageHeader, StatisticsCard, StatusBadge } from "@/components/shared";
import { ManualPayment } from "@/features/payments/manual-payment";
import {
  approveInvoiceAdjustment, cancelInvoice, createInvoiceAdjustment, getInvoice, rejectInvoiceAdjustment,
  type InvoiceAdjustment, type InvoiceDetail,
} from "@/lib/api/billing";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { z } from "zod";
import { isPositive, isZero, money } from "./decimal";
import { useFinancialAction } from "./financial-action";

export function InvoiceDetails({ tenantId, invoiceId }: { tenantId: string; invoiceId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const query = useQuery({
    queryKey: ["finance", tenantId, "invoice", invoiceId],
    queryFn: () => getInvoice(tenantId, invoiceId),
  });
  const cancel = useFinancialAction(tenantId);
  const invoice = query.data;
  if (query.error) return <ErrorAlert message={query.error.message} onRetry={() => void query.refetch()} />;
  if (!invoice) return <LoadingState label="Loading invoice…" />;
  const issued = invoice.status === "ISSUED";
  const currency = invoice.currencyCode;
  return (
    <div className="space-y-5">
      <PageHeader title={invoice.invoiceNumber} backHref="/admin/billing" backLabel="Billing"
        badge={<StatusBadge status={invoice.status} />} description={`Issued ${invoice.issueDate} · Due ${invoice.dueDate}`}
        actions={issued && isZero(invoice.paidAmount) && can(Permission.billingInvoiceCancel) &&
          <button className="control text-rose-700" onClick={() => cancel.confirm({
            title: "Cancel invoice?", description: `Cancel ${invoice.invoiceNumber} for ${invoice.totalAmount} ${currency}.`,
            destructive: true, requireReason: true,
            execute: async (reason) => {
              await cancelInvoice(tenantId, invoice.id, reason);
              return `Cancelled ${invoice.invoiceNumber}.`;
            },
          })}>Cancel invoice</button>} />
      {cancel.feedback}
      <div className="grid gap-3 sm:grid-cols-3">
        <StatisticsCard label="Total" value={`${invoice.totalAmount} ${currency}`} subtitle={`VAT (${invoice.vatRatePercent}%) ${invoice.taxAmount}`} />
        <StatisticsCard label="Paid" value={`${invoice.paidAmount} ${currency}`} />
        <StatisticsCard label="Balance due" value={`${invoice.balanceDue} ${currency}`} />
      </div>
      <section className="panel space-y-2 break-words text-sm">
        <h2 className="font-semibold">{invoice.tariffName} · {invoice.tariffCode}</h2>
        <p>Period: {invoice.billingPeriodName ?? invoice.billingPeriodId}</p>
        <p>Connection: {can(Permission.connectionRead) ?
          <Link className="text-sky-800 underline" href={`/admin/connections/${invoice.serviceConnectionId}`}>{invoice.connectionNumber ?? invoice.serviceConnectionId}</Link> :
          invoice.connectionNumber ?? invoice.serviceConnectionId}</p>
        <p>Billable consumption: {invoice.billableConsumption} {invoice.consumptionUnit} · {invoice.measuredFrom} – {invoice.measuredTo}</p>
        {invoice.replacesInvoiceId && <Link className="text-sky-800 underline" href={`/admin/billing/invoices/${invoice.replacesInvoiceId}`}>
          Replaces invoice {invoice.replacesInvoiceNumber ?? invoice.replacesInvoiceId}
        </Link>}
        {invoice.cancellationReason && <p>Cancellation: {invoice.cancellationReason}</p>}
      </section>
      <section className="panel space-y-3">
        <h2 className="font-semibold">Line items</h2>
        <DataTable data={invoice.items} searchable={false} columns={[
          { accessorKey: "lineNumber", header: "#" },
          { accessorKey: "description", header: "Description" },
          { accessorKey: "quantity", header: "Quantity", enableSorting: false },
          { accessorKey: "unitPrice", header: "Unit price", enableSorting: false },
          { accessorKey: "amount", header: `Amount (${currency})`, enableSorting: false },
        ]} />
      </section>
      {issued && can(Permission.paymentRecord) && isPositive(invoice.balanceDue) &&
        <ManualPayment tenantId={tenantId} invoice={invoice} />}
      <Adjustments tenantId={tenantId} invoice={invoice}
        canAdjust={issued && can(Permission.billingInvoiceAdjust)} canApprove={can(Permission.billingInvoiceAdjustApprove)} />
    </div>
  );
}

const adjustmentSchema = z.object({
  adjustmentType: z.enum(["CREDIT", "DEBIT"]),
  amount: money,
  reason: z.string().trim().min(1).max(500),
});

function Adjustments({ tenantId, invoice, canAdjust, canApprove }: {
  tenantId: string; invoice: InvoiceDetail; canAdjust: boolean; canApprove: boolean;
}) {
  const action = useFinancialAction(tenantId);
  function review(row: InvoiceAdjustment, decision: "approve" | "reject") {
    action.confirm({
      title: decision === "approve" ? "Approve adjustment?" : "Reject adjustment?",
      description: `${invoice.invoiceNumber} · ${row.adjustmentType} ${row.amount} ${invoice.currencyCode} · ${row.reason}`,
      decision,
      execute: async (reason) => {
        const result = decision === "approve"
          ? await approveInvoiceAdjustment(tenantId, invoice.id, row.id)
          : await rejectInvoiceAdjustment(tenantId, invoice.id, row.id, reason);
        return `Adjustment: ${result.status}.`;
      },
    });
  }
  if (!canAdjust && !invoice.adjustments.length) return null;
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Adjustments</h2>
      {action.feedback}
      <DataTable data={invoice.adjustments} searchable={false} emptyMessage="No adjustments." columns={[
        { accessorKey: "createdAt", header: "Requested" },
        { accessorKey: "adjustmentType", header: "Type" },
        { accessorKey: "amount", header: `Amount (${invoice.currencyCode})`, enableSorting: false },
        { accessorKey: "reason", header: "Reason" },
        { accessorKey: "status", header: "Status", cell: ({ row }) =>
          <><StatusBadge status={row.original.status} /> {row.original.rejectionReason}</> },
        { id: "actions", header: "", cell: ({ row }) => canApprove && row.original.status === "PENDING" &&
          <div className="flex gap-2">
            <button className="control" onClick={() => review(row.original, "approve")}>Approve</button>
            <button className="control text-rose-700" onClick={() => review(row.original, "reject")}>Reject</button>
          </div> },
      ]} />
      {canAdjust && <DynamicForm key={action.revision} schema={adjustmentSchema} busy={action.busy}
        fields={[
          { name: "adjustmentType", label: "Adjustment type", type: "select", options: [
            { value: "CREDIT", label: "Credit (reduces balance)" },
            { value: "DEBIT", label: "Debit (increases balance)" },
          ] },
          { name: "amount", label: "Adjustment amount", type: "text" },
          { name: "reason", label: "Adjustment reason", type: "textarea", colSpan: 2 },
        ]} submitLabel="Submit adjustment" onSubmit={(values) => action.confirm({
          title: "Submit adjustment?",
          description: `${values.adjustmentType} ${values.amount} ${invoice.currencyCode} on ${invoice.invoiceNumber} · ${values.reason}`,
          execute: async () => {
            const result = await createInvoiceAdjustment(tenantId, invoice.id, values);
            return `Adjustment: ${result.status}.`;
          },
        })} />}
    </section>
  );
}
