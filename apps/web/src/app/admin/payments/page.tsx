"use client";

import { DataTable, ErrorAlert, PageHeader, StatusBadge } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { serverPage } from "@/features/billing/financial-action";
import { Ledger, Receivables } from "@/features/payments/financial-reports";
import { ManualPayment } from "@/features/payments/manual-payment";
import { Statements } from "@/features/payments/statements";
import { getCustomer } from "@/lib/api/customers";
import { listPayments, type PaymentSummary } from "@/lib/api/payments";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";

export default function PaymentsPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Payments" description="Review payments, outstanding receivables and ledger reconciliation." />
      <TenantAccess permission={Permission.paymentRead}>
        {(tenantId) => <Payments tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function Payments({ tenantId }: { tenantId: string }) {
  const { can } = useTenantPermissions(tenantId);
  const [page, setPage] = useState(0);
  const payments = useQuery({
    queryKey: ["finance", tenantId, "payments", page],
    queryFn: () => listPayments(tenantId, { page }),
  });
  const customerIds = [...new Set((payments.data?.content ?? []).map((payment) => payment.customerId))];
  const customers = useQuery({
    queryKey: ["customers", tenantId, "payment-labels", customerIds],
    queryFn: async () => {
      const rows = await Promise.all(customerIds.map((id) => getCustomer(tenantId, id).catch(() => null)));
      return new Map(rows.filter((row) => row != null).map((row) => [row.id, `${row.customerNumber} — ${row.fullName}`]));
    },
    enabled: can(Permission.customerRead) && customerIds.length > 0,
  });
  return (
    <>
      <section className="panel space-y-3">
        <div className="flex flex-wrap items-center justify-between">
          <h2 className="font-semibold">Payment transactions</h2>
          {can(Permission.billingInvoiceRead) && <Link className="control" href="/admin/billing">View billing</Link>}
        </div>
        {payments.error ? <ErrorAlert message={payments.error.message} onRetry={() => void payments.refetch()} /> :
          <DataTable<PaymentSummary> loading={payments.isLoading} data={payments.data?.content ?? []}
            serverPage={serverPage(payments.data, setPage)} searchable={false} emptyMessage="No payments recorded yet."
            columns={[
              { accessorKey: "providerReference", header: "Reference", cell: ({ row }) =>
                <Link className="font-medium text-sky-800 hover:underline" href={`/admin/payments/${row.original.id}`}>{row.original.providerReference}</Link> },
              { accessorKey: "amount", header: "Amount", cell: ({ row }) => `${row.original.amount} ${row.original.currencyCode}` },
              { accessorKey: "unappliedAmount", header: "Unapplied", cell: ({ row }) => `${row.original.unappliedAmount} ${row.original.currencyCode}` },
              { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
              { accessorKey: "customerId", header: "Customer", cell: ({ row }) => {
                const label = customers.data?.get(row.original.customerId) ?? "Customer";
                return can(Permission.customerRead) ?
                  <Link className="text-sky-800 hover:underline" href={`/admin/customers/${row.original.customerId}`}>{label}</Link> : label;
              } },
              { accessorKey: "receivedAt", header: "Received" },
            ]} />}
      </section>
      {can(Permission.paymentRecord) && <ManualPayment tenantId={tenantId} />}
      <Receivables tenantId={tenantId} canListUnits={can(Permission.organizationRead)} />
      <Ledger tenantId={tenantId} />
      {can(Permission.paymentReconcile) && <Statements tenantId={tenantId} />}
    </>
  );
}
