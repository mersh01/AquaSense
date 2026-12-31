import { DataTable, ErrorAlert, LoadingState } from "@/components/shared";
import { listCustomerMaterials } from "@/lib/api/inventory";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";

function itemLabel(itemCode?: string | null, itemName?: string | null, inventoryItemId?: string) {
  if (itemCode && itemName) return `${itemCode} · ${itemName}`;
  return itemCode ?? itemName ?? inventoryItemId ?? "—";
}

export function ConnectionRegisteredMaterials({
  tenantId,
  connectionId,
}: {
  tenantId: string;
  connectionId: string;
}) {
  const materials = useQuery({
    queryKey: ["inventory", tenantId, "customer-materials", connectionId],
    queryFn: () => listCustomerMaterials(tenantId, 0, 50, { serviceConnectionId: connectionId }),
  });
  return (
    <section className="panel space-y-3">
      <h2 className="font-semibold">Registered materials</h2>
      <p className="text-sm text-slate-600">
        Items formally registered to this connection after approved field work or completed jobs.
      </p>
      {materials.error ? (
        <ErrorAlert message={materials.error.message} onRetry={() => void materials.refetch()} />
      ) : materials.isPending ? (
        <LoadingState />
      ) : !materials.data?.content.length ? (
        <p className="text-sm text-slate-600">No registered materials yet.</p>
      ) : (
        <DataTable
          data={materials.data.content}
          columns={[
            {
              accessorKey: "registeredAt",
              header: "Registered",
              cell: ({ row }) => formatDateTime(row.original.registeredAt),
            },
            {
              accessorKey: "inventoryItemId",
              header: "Item",
              cell: ({ row }) => itemLabel(row.original.itemCode, row.original.itemName, row.original.inventoryItemId),
            },
            { accessorKey: "quantity", header: "Qty" },
            { accessorKey: "registrationSource", header: "Source" },
            {
              accessorKey: "serialUnitId",
              header: "Serial",
              cell: ({ row }) => row.original.serialNumber ?? row.original.serialUnitId ?? "—",
            },
          ]}
          pageSize={50}
          searchable={false}
        />
      )}
    </section>
  );
}
