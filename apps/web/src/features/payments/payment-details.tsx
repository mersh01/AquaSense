"use client";

import { DataTable, DynamicForm, ErrorAlert, LoadingState, PageHeader, StatisticsCard, StatusBadge } from "@/components/shared";
import { amountUpTo, isPositive } from "@/features/billing/decimal";
import { useFinancialAction } from "@/features/billing/financial-action";
import { listInvoices } from "@/lib/api/billing";
import { getCustomer } from "@/lib/api/customers";
import { allocatePayment, getPayment, reconcilePayment, type PaymentDetail } from "@/lib/api/payments";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import Link from "next/link";
import { z } from "zod";
import { Refunds } from "./refunds";

export function PaymentDetails({ tenantId, paymentId }: { tenantId: string; paymentId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const query = useQuery({
    queryKey: ["finance", tenantId, "payment", paymentId],
    queryFn: () => getPayment(tenantId, paymentId),
  });
  const payment = query.data;
  const canReadInvoices = can(Permission.billingInvoiceRead);
  const customer = useQuery({
    queryKey: ["customers", tenantId, payment?.customerId],
    queryFn: () => getCustomer(tenantId, payment!.customerId),
    enabled: Boolean(payment?.customerId) && can(Permission.customerRead),
  });
  const invoices = useQuery({
    queryKey: ["finance", tenantId, "customer-invoices", payment?.customerId, "labels"],
    queryFn: () => listInvoices(tenantId, { customerId: payment!.customerId, page: 0, size: 50 }),
    enabled: Boolean(payment?.customerId) && canReadInvoices,
  });
  if (query.error) return <ErrorAlert message={query.error.message} onRetry={() => void query.refetch()} />;
  if (!payment) return <LoadingState label="Loading payment…" />;
  const currency = payment.currencyCode;
  const invoiceLabels = new Map((invoices.data?.content ?? []).map((invoice) => [invoice.id, invoice.invoiceNumber]));
  const invoiceLabel = (invoiceId: string, invoiceNumber?: string | null) =>
    invoiceNumber ?? invoiceLabels.get(invoiceId) ?? "Invoice";
  const refundable = ["VERIFIED", "PARTIALLY_REFUNDED"].includes(payment.status);
  return (
    <div className="space-y-5">
      <PageHeader title={payment.providerReference} backHref="/admin/payments" backLabel="Payments"
        description={`${payment.provider} payment · ${payment.amount} ${currency}`} badge={<StatusBadge status={payment.status} />} />
      <div className="grid gap-3 sm:grid-cols-3">
        <StatisticsCard label="Allocated" value={`${payment.allocatedAmount} ${currency}`} />
        <StatisticsCard label="Unapplied" value={`${payment.unappliedAmount} ${currency}`} />
        <StatisticsCard label="Refunded" value={`${payment.refundedAmount} ${currency}`} />
      </div>
      <section className="panel space-y-2 break-words text-sm">
        <p>Customer: {customer.data ? `${customer.data.customerNumber} — ${customer.data.fullName}` : "Customer"}</p>
        <p>Received: {payment.receivedAt}</p>
        <p>Verified: {payment.verifiedAt ?? "—"}</p>
      </section>
      <section className="panel space-y-3">
        <h2 className="font-semibold">Allocations</h2>
        <DataTable data={payment.allocations} searchable={false} emptyMessage="No invoice allocations yet." columns={[
          { accessorKey: "invoiceId", header: "Invoice", cell: ({ row }) => canReadInvoices ?
            <Link className="text-sky-800 underline" href={`/admin/billing/invoices/${row.original.invoiceId}`}>{invoiceLabel(row.original.invoiceId, row.original.invoiceNumber)}</Link> :
            invoiceLabel(row.original.invoiceId, row.original.invoiceNumber) },
          { accessorKey: "allocatedAmount", header: `Original allocation (${currency})`, enableSorting: false },
          { accessorKey: "createdAt", header: "Created" },
        ]} />
        {can(Permission.paymentRecord) && canReadInvoices && payment.status === "VERIFIED" && isPositive(payment.unappliedAmount) &&
          <Allocate tenantId={tenantId} payment={payment} canReadInvoices={canReadInvoices} />}
      </section>
      <Refunds tenantId={tenantId} payment={payment} canRefund={refundable && can(Permission.paymentRefund)}
        canApprove={can(Permission.paymentRefundApprove)} />
      {can(Permission.paymentReconcile) && (refundable || payment.status === "REFUNDED") &&
        <Reconcile tenantId={tenantId} payment={payment} />}
    </div>
  );
}

type Props = { tenantId: string; payment: PaymentDetail };

function Allocate({ tenantId, payment, canReadInvoices }: Props & { canReadInvoices: boolean }) {
  const action = useFinancialAction(tenantId);
  const [invoiceSearch, setInvoiceSearch] = useState("");
  const query = useQuery({
    queryKey: ["finance", tenantId, "customer-invoices", payment.customerId, invoiceSearch],
    queryFn: () => listInvoices(tenantId, { customerId: payment.customerId, page: 0, size: 50, q: invoiceSearch }),
    enabled: canReadInvoices,
  });
  const invoices = canReadInvoices ? (query.data?.content ?? []).filter((invoice) =>
    invoice.status === "ISSUED" && isPositive(invoice.balanceDue) && invoice.currencyCode === payment.currencyCode &&
    !payment.allocations.some((allocation) => allocation.invoiceId === invoice.id)) : [];
  const schema = z.object({
    invoiceId: z.string().trim().pipe(z.guid()),
    allocatedAmount: amountUpTo(payment.unappliedAmount),
  }).refine(({ allocatedAmount, invoiceId }) => {
    const invoice = invoices.find((item) => item.id === invoiceId);
    return !canReadInvoices || Boolean(invoice && amountUpTo(invoice.balanceDue).safeParse(allocatedAmount).success);
  }, { path: ["allocatedAmount"], message: "Choose an eligible invoice and an amount within its balance." });
  return (
    <div className="space-y-3">
      <h3 className="font-medium">Apply unapplied balance</h3>
      {action.feedback}
      <ErrorAlert message={query.error?.message} onRetry={() => void query.refetch()} />
      {query.isLoading && <LoadingState label="Loading customer invoices…" />}
      <DynamicForm key={action.revision} schema={schema} busy={action.busy || query.isLoading}
        fields={[
          { name: "invoiceId", label: "Invoice", type: "searchable-select",
            placeholder: !invoices.length ? "No eligible invoices loaded" : "Select an invoice",
            onSearch: setInvoiceSearch, loading: query.isFetching, error: query.error?.message,
            emptyMessage: "No eligible invoices match",
            options: invoices.map((invoice) => ({ value: invoice.id, label: `${invoice.invoiceNumber} · ${invoice.balanceDue} ${invoice.currencyCode} due` })) },
          { name: "allocatedAmount", label: "Allocation amount", type: "text", placeholder: payment.unappliedAmount },
        ]} submitLabel="Allocate to invoice" onSubmit={(input) => action.confirm({
          title: "Allocate payment?",
          description: `Apply ${input.allocatedAmount} ${payment.currencyCode} from ${payment.providerReference} to ${invoices.find((invoice) => invoice.id === input.invoiceId)?.invoiceNumber ?? input.invoiceId}.`,
          execute: async () => {
            await allocatePayment(tenantId, payment.id, input);
            return "Allocation recorded.";
          },
        })} />
    </div>
  );
}

const reconcileSchema = z.object({
  reconciliationReference: z.string().trim().min(1).max(200),
  notes: z.string().trim().optional(),
});

function Reconcile({ tenantId, payment }: Props) {
  const action = useFinancialAction(tenantId);
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Payment reconciliation</h2>
      {action.feedback}
      {!action.revision && <DynamicForm schema={reconcileSchema} fields={[
        { name: "reconciliationReference", label: "Reconciliation reference", type: "text" },
        { name: "notes", label: "Notes (optional)", type: "text" },
      ]} busy={action.busy} submitLabel="Reconcile payment" onSubmit={(input) => action.confirm({
        title: "Reconcile payment?", description: `${payment.providerReference} against ${input.reconciliationReference}.`,
        execute: async () => {
          const result = await reconcilePayment(tenantId, payment.id, input);
          return `${result.reconciliationReference}: ${result.status}.`;
        },
      })} />}
    </section>
  );
}
