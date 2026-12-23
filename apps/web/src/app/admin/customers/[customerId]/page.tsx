"use client";

import { DataTable, ErrorAlert, LoadingState, PageHeader, StatusBadge, SuccessBanner } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { AccountTransfer } from "@/features/customers/account-transfer";
import { CustomerPortalLink, CustomerProfileForm, OpenCustomerAccount } from "@/features/customers/customer-admin-actions";
import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import { getCustomer, listCustomerAccounts, updateCustomerAccountBillingClass, type CustomerAccount } from "@/lib/api/customers";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useState } from "react";

export default function CustomerDetailPage() {
  const { customerId } = useParams<{ customerId: string }>();
  const { can } = useTenantPermissions(useActiveTenantId());
  return <TenantAccess permission={Permission.customerRead}>
    {(tenantId) => <CustomerDetail key={customerId} tenantId={tenantId} customerId={customerId} can={can} />}
  </TenantAccess>;
}

function CustomerDetail({ tenantId, customerId, can }: {
  tenantId: string; customerId: string; can: (code: string) => boolean;
}) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const customer = useQuery({
    queryKey: ["customer", tenantId, customerId],
    queryFn: () => getCustomer(tenantId, customerId),
  });
  const accounts = useQuery({
    queryKey: ["accounts", tenantId, customerId],
    queryFn: () => listCustomerAccounts(tenantId, customerId),
    enabled: customer.isSuccess,
  });
  const connections = useQuery({
    queryKey: ["connections", tenantId, "customer", customerId, page],
    queryFn: () => listConnections(tenantId, page, 20, { customerId }),
    enabled: customer.isSuccess && can(Permission.connectionRead),
  });
  const billing = useMutation({
    mutationFn: ({ id, value }: { id: string; value: string }) =>
      updateCustomerAccountBillingClass(tenantId, customerId, id, value),
    onSuccess: () => client.invalidateQueries({ queryKey: ["accounts", tenantId, customerId] }),
  });
  return (
    <div className="space-y-6">
      <PageHeader title={customer.data?.fullName ?? "Customer"} backHref="/admin/customers" backLabel="Customers"
        badge={customer.data && <StatusBadge status={customer.data.status} />}
        description={customer.data?.customerNumber} />
      <ErrorAlert message={customer.error?.message} onRetry={() => void customer.refetch()} />
      {customer.isLoading && <LoadingState />}
      {customer.isSuccess && <>
        {can(Permission.customerUpdate) && customer.data && <CustomerProfileForm tenantId={tenantId} customer={customer.data} />}
        {can(Permission.customerUpdate) && <CustomerPortalLink tenantId={tenantId} customerId={customerId} />}
        <section className="space-y-3">
          <h2 className="font-semibold">Accounts</h2>
          <ErrorAlert message={accounts.error?.message} onRetry={() => void accounts.refetch()} />
          <ErrorAlert message={billing.error?.message} />
          <SuccessBanner message={billing.isSuccess ? "Billing class updated." : null} />
          {!accounts.isError && <DataTable<CustomerAccount> data={accounts.data ?? []} loading={accounts.isLoading}
            searchable={false} emptyMessage="No accounts." columns={[
              { accessorKey: "accountNumber", header: "Account number" },
              { accessorKey: "accountType", header: "Type" },
              { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
              { accessorKey: "billingCustomerClass", header: "Billing class", cell: ({ row: { original: item } }) =>
                can(Permission.customerUpdate) ? (
                  <input key={`${item.id}-${item.billingCustomerClass}`} aria-label={`Billing class for ${item.accountNumber}`}
                    defaultValue={item.billingCustomerClass ?? ""} maxLength={50} disabled={billing.isPending}
                    className="w-40 rounded-md border px-2 py-1" placeholder="e.g. RESIDENTIAL"
                    onBlur={(event) => {
                      const value = event.target.value.trim();
                      if (value !== (item.billingCustomerClass ?? "")) billing.mutate({ id: item.id, value });
                    }} />
                ) : item.billingCustomerClass ?? "—" },
            ]} />}
        </section>
        {can(Permission.customerCreate) && <OpenCustomerAccount tenantId={tenantId} customerId={customerId} />}
        {can(Permission.customerAccountTransfer) && accounts.data &&
          <AccountTransfer tenantId={tenantId} customerId={customerId} accounts={accounts.data} />}
        {can(Permission.connectionRead) && <section className="space-y-3">
          <h2 className="font-semibold">Service connections</h2>
          <ErrorAlert message={connections.error?.message} onRetry={() => void connections.refetch()} />
          {!connections.isError && <DataTable<ServiceConnection>
            data={connections.data?.content ?? []} loading={connections.isLoading} searchable={false}
            emptyMessage="No connections for this customer." pageSize={20}
            serverPage={{ index: page, count: connections.data?.totalPages ?? 0, total: connections.data?.totalElements ?? 0, onChange: setPage }}
            columns={[
              { accessorKey: "connectionNumber", header: "Number", cell: ({ row }) => (
                <Link href={`/admin/connections/${row.original.id}`} className="text-sky-800 hover:underline">{row.original.connectionNumber}</Link>
              ) },
              { accessorKey: "serviceType", header: "Type" },
              { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            ]} />}
          {can(Permission.connectionCreate) && <Link href="/admin/connections" className="text-sm text-sky-800 hover:underline">Register a connection</Link>}
        </section>}
      </>}
    </div>
  );
}
