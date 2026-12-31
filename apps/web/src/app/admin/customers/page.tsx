"use client";

import { DataTable, ErrorAlert, PageHeader, StatusBadge } from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { ConnectionApplications } from "@/features/customers/connection-applications";
import { CustomerImport, CustomerRegistration } from "@/features/customers/customer-registration";
import { listCustomers, type Customer } from "@/lib/api/customers";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import Link from "next/link";
import { useState } from "react";

export default function CustomersAdminPage() {
  const { can } = useTenantPermissions(useActiveTenantId());
  return (
    <div className="space-y-6">
      <PageHeader title="Customers" description="Search by name or customer number to view accounts and service connections." />
      <TenantAccess permission={Permission.customerRead}>
        {(tenantId) => <CustomerDirectory tenantId={tenantId} canCreate={can(Permission.customerCreate)}
          canCreateConnection={can(Permission.connectionCreate)}
          canReview={can(Permission.customerRegistrationReview)} />}
      </TenantAccess>
    </div>
  );
}

function CustomerDirectory({ tenantId, canCreate, canCreateConnection, canReview }: {
  tenantId: string; canCreate: boolean; canCreateConnection: boolean; canReview: boolean;
}) {
  const [search, setSearch] = useState("");
  const [page, setPage] = useState(0);
  const customers = useQuery({
    queryKey: ["customers", tenantId, search, page],
    queryFn: () => listCustomers(tenantId, page, 20, search),
  });

  return (
    <>
      <form className="flex flex-wrap gap-2 text-sm" onSubmit={(event) => {
        event.preventDefault();
        const text = String(new FormData(event.currentTarget).get("search")).trim();
        if (page === 0 && search === text) void customers.refetch();
        setSearch(text);
        setPage(0);
      }}>
        <input name="search" type="search" aria-label="Search name or number" placeholder="Search name or number"
          className="min-w-0 rounded-md border border-slate-300 px-3 py-2 sm:w-80" />
        <button className="rounded-md bg-sky-700 px-4 py-2 text-white">Search</button>
      </form>
      <ErrorAlert message={customers.error?.message} onRetry={() => void customers.refetch()} />
      {!customers.isError && <DataTable<Customer>
        data={customers.data?.content ?? []}
        loading={customers.isLoading}
        searchable={false}
        emptyMessage={search ? "No customers match your search." : "No customers registered yet."}
        pageSize={20}
        serverPage={{ index: page, count: customers.data?.totalPages ?? 0, total: customers.data?.totalElements ?? 0, onChange: setPage }}
        columns={[
          { accessorKey: "customerNumber", header: "Number" },
          { accessorKey: "fullName", header: "Name", cell: ({ row }) => (
            <Link href={`/admin/customers/${row.original.id}`} className="text-sky-800 hover:underline">{row.original.fullName}</Link>
          ) },
          { accessorKey: "customerType", header: "Type" },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        ]}
      />}
      {canReview && <ConnectionApplications tenantId={tenantId} />}
      {canCreate && (
        <div className="grid items-start gap-5 xl:grid-cols-2">
          <CustomerRegistration tenantId={tenantId} />
          <CustomerImport tenantId={tenantId} canCreateConnection={canCreateConnection} />
        </div>
      )}
    </>
  );
}
