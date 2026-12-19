import { DataTable, ErrorAlert, StatusBadge, type DataTableProps } from "@/components/shared";
import {
  listInventoryItems, listSerialUnits, listStockBalances, listStockLocations, listStockMovements,
} from "@/lib/api/inventory";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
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
  const needsChoices = operations || (locations && counts && can(Permission.inventoryStockCountManage));
  const [filter, setFilter] = useState("");
  const [siteSearch, setSiteSearch] = useState("");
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
  return (
    <>
      {needsChoices && (
        <>
          <ErrorAlert message={items.error?.message} onRetry={() => void items.refetch()} />
          <ErrorAlert message={sites.error?.message} onRetry={() => void sites.refetch()} />
          {(filter || (items.data?.totalElements ?? 0) > 100) && (
            <label className="block text-sm">Find items for stock operations (first 100 matches)
              <input className="control ml-2" type="search" value={filter} onChange={(e) => setFilter(e.target.value)} />
            </label>
          )}
          {(siteSearch || (sites.data?.totalElements ?? 0) > 100) && (
            <label className="block text-sm">Find locations for stock operations (first 100 matches)
              <input className="control ml-2" type="search" value={siteSearch} onChange={(e) => setSiteSearch(e.target.value)} />
            </label>
          )}
        </>
      )}
      {operations && <StockOperations key={JSON.stringify([filter, siteSearch])} tenantId={tenantId} {...options}
        move={can(Permission.inventoryMovementManage)} serial={can(Permission.inventorySerialManage)} />}
      {counts && <StockCounts tenantId={tenantId} {...options} filter={filter}
        manage={locations && can(Permission.inventoryStockCountManage)}
        approve={can(Permission.inventoryStockCountApprove)} />}
      <InventoryTable tenantId={tenantId} title="Items" resource="items" load={listInventoryItems} search columns={[
        { accessorKey: "itemCode", header: "Code" }, { accessorKey: "name", header: "Name" },
        { accessorKey: "category", header: "Category" }, { accessorKey: "unitOfMeasure", header: "Unit" },
        { accessorKey: "tracksSerial", header: "Tracking", cell: ({ row }) => row.original.tracksSerial ? "Serial" : "Quantity" },
        { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
      ]} />
      {locations && <InventoryTable tenantId={tenantId} title="Locations" resource="locations" load={listStockLocations} search columns={[
        { accessorKey: "code", header: "Code" }, { accessorKey: "name", header: "Name" },
        { accessorKey: "organizationUnitId", header: "Organization unit" },
        { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
      ]} />}
      {can(Permission.inventoryMovementRead) && (
        <>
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
    </>
  );
}
