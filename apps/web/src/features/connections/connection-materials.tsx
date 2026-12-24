import { DataTable, ErrorAlert, LoadingState } from "@/components/shared";
import { listCustomerMaterials, listInventoryItems } from "@/lib/api/inventory";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";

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
  const items = useQuery({
    queryKey: ["inventory-labels", tenantId, "items"],
    queryFn: async () => {
      const page = await listInventoryItems(tenantId, 0, 100);
      return new Map(page.content.map((item) => [item.id, `${item.itemCode} · ${item.name}`]));
    },
    enabled: Boolean(materials.data?.content.length),
  });
  const label = (id: string) => items.data?.get(id) ?? id;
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
              cell: ({ row }) => label(row.original.inventoryItemId),
            },
            { accessorKey: "quantity", header: "Qty" },
            { accessorKey: "registrationSource", header: "Source" },
            {
              accessorKey: "serialUnitId",
              header: "Serial",
              cell: ({ row }) => row.original.serialUnitId ?? "—",
            },
          ]}
          pageSize={50}
          searchable={false}
        />
      )}
    </section>
  );
}