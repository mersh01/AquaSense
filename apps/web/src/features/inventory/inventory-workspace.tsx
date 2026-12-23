import { DataTable, ErrorAlert, StatusBadge, type DataTableProps } from "@/components/shared";
import {
  listInventoryItems, listLowStockBalances, listSerialUnits, listStockBalances, listStockLocations, listStockMovements,
  type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { ItemRegistration, LocationRegistration } from "./inventory-catalog";
import { EditInventoryItem, EditStockLocation } from "./inventory-edit";
import { StockCounts } from "./stock-counts";
import { StockOperations } from "./stock-operations";

function InventoryTable<T>({ tenantId, title, resource, load, columns, search }: {
  tenantId: string;
  title: string;
  resource: string;
  load: (tenant: string, page: number, size: number, search: string) => Promise<{ content: T[]; totalElements: number }>;
  columns: DataTableProps<T>["columns"];
  search?: boolean;
}) {
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState("");
  const result = useQuery({
    queryKey: ["inventory", tenantId, resource, page, filter],
    queryFn: () => load(tenantId, page, 20, filter),
  });
  const total = result.data?.totalElements ?? 0;
  return (
    <section className="panel space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">{title}</h2>
        {search && (
          <input className="control" type="search" value={filter} aria-label={`Search ${title}`} placeholder={`Search ${title}`}
            onChange={(event) => { setPage(0); setFilter(event.target.value); }} />
        )}
      </div>
      {result.error ? <ErrorAlert message={result.error.message} onRetry={() => void result.refetch()} /> : (
        <DataTable data={result.data?.content ?? []} columns={columns} loading={result.isPending}
          pageSize={20} searchable={false} serverPage={{ index: page, count: Math.ceil(total / 20), total, onChange: setPage }} />
      )}
    </section>
  );
}

export function InventoryWorkspace({ tenantId }: { tenantId: string }) {
  const { can, canAny } = useTenantPermissions(tenantId);
  const locations = can(Permission.inventoryLocationRead);
  const counts = can(Permission.inventoryStockCountRead);
  const operations = locations && canAny(Permission.inventoryMovementManage, Permission.inventorySerialManage);
  const canManageItem = can(Permission.inventoryItemManage);
  const canManageLocation = locations && can(Permission.inventoryLocationManage);
  const canManageCounts = locations && counts && can(Permission.inventoryStockCountManage);
  const needsChoices = operations || canManageCounts;
  const showActionColumn = canManageItem || canManageLocation || operations || counts;
  const [filter, setFilter] = useState("");
  const [siteSearch, setSiteSearch] = useState("");
  const [editItem, setEditItem] = useState<InventoryItem | null>(null);
  const [editLocation, setEditLocation] = useState<StockLocation | null>(null);
  const items = useQuery({
    queryKey: ["inventory-options", tenantId, "items", filter],
    queryFn: () => listInventoryItems(tenantId, 0, 100, filter),
    enabled: needsChoices,
  });
  const sites = useQuery({
    queryKey: ["inventory-options", tenantId, "locations", siteSearch],
    queryFn: () => listStockLocations(tenantId, 0, 100, siteSearch),
    enabled: needsChoices,
  });
  const options = {
    items: items.data?.content.filter((i) => i.status === "ACTIVE") ?? [],
    locations: sites.data?.content.filter((s) => s.status === "ACTIVE") ?? [],
  };

  const tables = (
    <div className="min-w-0 space-y-5">
      <InventoryTable tenantId={tenantId} title="Items" resource="items" load={listInventoryItems} search columns={[
        { accessorKey: "itemCode", header: "Code" }, { accessorKey: "name", header: "Name" },
        { accessorKey: "category", header: "Category" }, { accessorKey: "unitOfMeasure", header: "Unit" },
        { accessorKey: "tracksSerial", header: "Tracking", cell: ({ row }) => row.original.tracksSerial ? "Serial" : "Quantity" },
        { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        ...(canManageItem ? [{
          id: "edit", header: "", cell: ({ row }: { row: { original: InventoryItem } }) => (
            <button className="text-sky-800 hover:underline" onClick={() => setEditItem(row.original)}>Edit</button>
          ),
        }] : []),
      ]} />
      {locations && <InventoryTable tenantId={tenantId} title="Locations" resource="locations" load={listStockLocations} search columns={[
        { accessorKey: "code", header: "Code" }, { accessorKey: "name", header: "Name" },
        { accessorKey: "organizationUnitId", header: "Organization unit" },
        { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
        ...(canManageLocation ? [{
          id: "edit", header: "", cell: ({ row }: { row: { original: StockLocation } }) => (
            <button className="text-sky-800 hover:underline" onClick={() => setEditLocation(row.original)}>Edit</button>
          ),
        }] : []),
      ]} />}
      {can(Permission.inventoryMovementRead) && (
        <>
          <InventoryTable tenantId={tenantId} title="Low stock" resource="low-stock" load={listLowStockBalances} columns={[
            { accessorKey: "inventoryItemId", header: "Item" }, { accessorKey: "stockLocationId", header: "Location" },
            { accessorKey: "quantityOnHand", header: "On hand" },
          ]} />
          <InventoryTable tenantId={tenantId} title="Balances" resource="balances" load={listStockBalances} columns={[
            { accessorKey: "inventoryItemId", header: "Item" }, { accessorKey: "stockLocationId", header: "Location" },
            { accessorKey: "quantityOnHand", header: "On hand" },
          ]} />
          <InventoryTable tenantId={tenantId} title="Recent movements" resource="movements" load={listStockMovements} columns={[
            { accessorKey: "createdAt", header: "When", cell: ({ row }) => formatDateTime(row.original.createdAt) },
            { accessorKey: "movementType", header: "Movement" }, { accessorKey: "quantity", header: "Quantity" },
            { accessorKey: "inventoryItemId", header: "Item" }, { accessorKey: "stockLocationId", header: "Location" },
            { accessorKey: "referenceNumber", header: "Reference" },
          ]} />
        </>
      )}
      {can(Permission.inventorySerialRead) && (
        <InventoryTable tenantId={tenantId} title="Serialized units" resource="serials" search
          load={(id, page, size, q) => listSerialUnits(id, page, size, { q })} columns={[
            { accessorKey: "serialNumber", header: "Serial number" },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { accessorKey: "stockLocationId", header: "Location" }, { accessorKey: "deviceId", header: "Device" },
          ]} />
      )}
    </div>
  );

  return (
    <div className={showActionColumn ? "grid items-start gap-6 xl:grid-cols-[minmax(300px,380px)_1fr]" : ""}>
      {showActionColumn && (
        <aside className="space-y-5" aria-label="Inventory actions">
          {needsChoices && (
            <>
              <ErrorAlert message={items.error?.message} onRetry={() => void items.refetch()} />
              <ErrorAlert message={sites.error?.message} onRetry={() => void sites.refetch()} />
              {(filter || (items.data?.totalElements ?? 0) > 100) && (
                <label className="block text-sm">Find items for stock work (first 100 matches)
                  <input className="control mt-1 w-full" type="search" value={filter} onChange={(e) => setFilter(e.target.value)} />
                </label>
              )}
              {(siteSearch || (sites.data?.totalElements ?? 0) > 100) && (
                <label className="block text-sm">Find locations for stock work (first 100 matches)
                  <input className="control mt-1 w-full" type="search" value={siteSearch} onChange={(e) => setSiteSearch(e.target.value)} />
                </label>
              )}
            </>
          )}
          {canManageItem && <ItemRegistration tenantId={tenantId} />}
          {canManageLocation && <LocationRegistration tenantId={tenantId} />}
          {operations && <StockOperations key={JSON.stringify([filter, siteSearch])} tenantId={tenantId} {...options}
            move={can(Permission.inventoryMovementManage)} serial={can(Permission.inventorySerialManage)} />}
          {counts && (
            <details className="panel space-y-3 open:[&>summary]:mb-2">
              <summary className="cursor-pointer font-semibold">Physical stock counts</summary>
              <StockCounts tenantId={tenantId} {...options} filter={filter}
                manage={canManageCounts}
                approve={can(Permission.inventoryStockCountApprove)} />
            </details>
          )}
        </aside>
      )}
      {tables}
      {editItem && <EditInventoryItem tenantId={tenantId} item={editItem} onClose={() => setEditItem(null)} />}
      {editLocation && <EditStockLocation tenantId={tenantId} location={editLocation} onClose={() => setEditLocation(null)} />}
    </div>
  );
}