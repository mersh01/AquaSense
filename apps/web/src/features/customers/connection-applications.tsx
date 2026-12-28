"use client";

import { CustomerSelect, DataTable, ErrorAlert, StatusBadge, SuccessBanner } from "@/components/shared";
import {
  approveConnectionApplication, listConnectionApplications, rejectConnectionApplication,
  type ConnectionApplication,
} from "@/lib/api/staff";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";

export function ConnectionApplications({ tenantId }: { tenantId: string }) {
  const client = useQueryClient();
  const [customerByApp, setCustomerByApp] = useState<Record<string, string>>({});
  const applications = useQuery({
    queryKey: ["connection-applications", tenantId],
    queryFn: () => listConnectionApplications(tenantId, "PENDING"),
  });
  const approve = useMutation({
    mutationFn: ({ id, customerId }: { id: string; customerId: string }) =>
      approveConnectionApplication(tenantId, id, customerId),
    onSuccess: () => client.invalidateQueries({ queryKey: ["connection-applications", tenantId] }),
  });
  const reject = useMutation({
    mutationFn: (id: string) => rejectConnectionApplication(tenantId, id),
    onSuccess: () => client.invalidateQueries({ queryKey: ["connection-applications", tenantId] }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Connection applications</h2>
      <p className="text-sm text-slate-600">Review customer self-registration requests and link each approved applicant to an existing customer.</p>
      <SuccessBanner message={approve.isSuccess ? "Application approved." : reject.isSuccess ? "Application rejected." : null} />
      <ErrorAlert message={(applications.error ?? approve.error ?? reject.error)?.message} />
      <DataTable<ConnectionApplication>
        data={applications.data ?? []}
        loading={applications.isLoading}
        emptyMessage="No pending connection applications."
        columns={[
          { accessorKey: "phoneE164", header: "Phone" },
          { accessorKey: "serviceAddress", header: "Address", cell: ({ row }) => row.original.serviceAddress || "—" },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          { accessorKey: "createdAt", header: "Submitted", cell: ({ row }) => formatDateTime(row.original.createdAt) },
          {
            id: "review", header: "Review",
            cell: ({ row }) => (
              <div className="min-w-64 space-y-2">
                <CustomerSelect tenantId={tenantId} value={customerByApp[row.original.id] ?? ""}
                  onChange={(id) => setCustomerByApp((current) => ({ ...current, [row.original.id]: id }))} />
                <div className="flex gap-2">
                  <button className="control" disabled={!customerByApp[row.original.id] || approve.isPending}
                    onClick={() => approve.mutate({ id: row.original.id, customerId: customerByApp[row.original.id] })}>
                    Approve
                  </button>
                  <button className="control text-rose-700" disabled={reject.isPending}
                    onClick={() => reject.mutate(row.original.id)}>Reject</button>
                </div>
              </div>
            ),
          },
        ]}
      />
    </section>
  );
}
