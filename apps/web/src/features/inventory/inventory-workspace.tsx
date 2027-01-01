"use client";

import { DataTable, DetailDrawer, ErrorAlert, StatusBadge, type DataTableProps } from "@/components/shared";
import {
  listInventoryItems, listLowStockBalances, listSerialUnits, listStockBalances, listStockLocations, listStockMovements,
  type InventoryItem, type StockLocation,
} from "@/lib/api/inventory";
import { listOrganizationUnits } from "@/lib/api/organization";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useLocaleFormatters } from "@/i18n/format";
import { useQuery } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useMemo, useState } from "react";
import { ItemRegistration, LocationRegistration } from "./inventory-catalog";
import { EditInventoryItem, EditStockLocation } from "./inventory-edit";
import { MaterialRequests } from "./material-requests";
import { StockCounts } from "./stock-counts";
import { StockOperations } from "./stock-operations";

type TabId = "requests" | "stock" | "materials" | "counts" | "setup";

function InventoryTable<T>({ tenantId, title, resource, load, columns, search }: {
  tenantId: string;
  title: string;
  resource: string;
  load: (tenant: string, page: number, size: number, search: string) => Promise<{ content: T[]; totalElements: number }>;
  columns: DataTableProps<T>["columns"];
  search?: boolean;
}) {
  const t = useTranslations();
  const [page, setPage] = useState(0);
  const [filter, setFilter] = useState("");
  const result = useQuery({
    queryKey: ["inventory", tenantId, resource, page, filter],
    queryFn: () => load(tenantId, page, 20, filter),
  });
  const total = result.data?.totalElements ?? 0;
  const searchLabel = t("inventory.searchTitle", { title });
  return (
    <section className="panel space-y-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 className="font-semibold">{title}</h2>
        {search && (
          <input className="control" type="search" value={filter} aria-label={searchLabel} placeholder={searchLabel}
            onChange={(event) => { setPage(0); setFilter(event.target.value); }} />
        )}
      </div>
      {result.error ? <ErrorAlert message={result.error.message} onRetry={() => void result.refetch()} /> : (
        <DataTable data={result.data?.content ?? []} columns={columns} loading={result.isPending}
          pageSize={20} searchable={false}
          serverPage={{ index: page, count: Math.max(1, Math.ceil(total / 20)), total, onChange: setPage }} />
      )}
    </section>
  );
}

function itemName(row: { itemCode?: string | null; itemName?: string | null; inventoryItemId: string }, fallback: (id: string) => string) {
  if (row.itemCode && row.itemName) return `${row.itemCode} · ${row.itemName}`;
  return row.itemName || row.itemCode || fallback(row.inventoryItemId);
}

function locationName(row: { locationName?: string | null; stockLocationId: string }, fallback: (id: string) => string) {
  return row.locationName || fallback(row.stockLocationId);
}

export function InventoryWorkspace({ tenantId }: { tenantId: string }) {
  const t = useTranslations();
  const { formatDateTime } = useLocaleFormatters();
  const { can, canAny } = useTenantPermissions(tenantId);
  const locations = can(Permission.inventoryLocationRead);
  const counts = can(Permission.inventoryStockCountRead);
  const movementRead = can(Permission.inventoryMovementRead);
  const serialRead = can(Permission.inventorySerialRead);
  const materialRead = can(Permission.inventoryMaterialRead);
  const materialSubmit = can(Permission.inventoryMaterialRequest);
  const materialAny = materialRead || materialSubmit;
  const operations = locations && canAny(Permission.inventoryMovementManage, Permission.inventorySerialManage);
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: locations && can(Permission.organizationRead),
  });
  const unitLabel = (id: string | null | undefined) => {
    if (!id) return "—";
    const rows = Array.isArray(units.data) ? units.data : [];
    const unit = rows.find((entry) => entry.id === id);
    return unit ? `${unit.code} — ${unit.name}` : t("common.organizationUnit");
  };
  const canManageItem = can(Permission.inventoryItemManage);
  const canManageLocation = locations && can(Permission.inventoryLocationManage);
  const canManageCounts = locations && counts && can(Permission.inventoryStockCountManage);
  const needsChoices = operations || canManageCounts || materialAny;
  const [editItem, setEditItem] = useState<InventoryItem | null>(null);
  const [editLocation, setEditLocation] = useState<StockLocation | null>(null);
  const [setupOpen, setSetupOpen] = useState<"item" | "location" | null>(null);
  const [stockOpen, setStockOpen] = useState(false);
  const items = useQuery({
    queryKey: ["inventory-options", tenantId, "items"],
    queryFn: () => listInventoryItems(tenantId, 0, 50),
    enabled: needsChoices,
  });
  const sites = useQuery({
    queryKey: ["inventory-options", tenantId, "locations"],
    queryFn: () => listStockLocations(tenantId, 0, 50),
    enabled: needsChoices,
  });
  const options = {
    items: items.data?.content.filter((i) => i.status === "ACTIVE") ?? [],
    locations: sites.data?.content.filter((s) => s.status === "ACTIVE") ?? [],
  };
  const itemFallback = (id: string) => options.items.find((item) => item.id === id)
    ? `${options.items.find((item) => item.id === id)!.itemCode} · ${options.items.find((item) => item.id === id)!.name}`
    : t("inventory.itemFallback");
  const locationFallback = (id: string) => {
    const location = options.locations.find((entry) => entry.id === id);
    return location ? `${location.code} · ${location.name}` : t("inventory.locationFallback");
  };

  const tabs = useMemo(() => {
    const next: { id: TabId; label: string }[] = [];
    if (materialAny) next.push({ id: "requests", label: t("inventory.requests") });
    if (movementRead || serialRead || operations) next.push({ id: "stock", label: t("inventory.stock") });
    if (materialRead) next.push({ id: "materials", label: t("inventory.materials") });
    if (counts) next.push({ id: "counts", label: t("inventory.counts") });
    next.push({ id: "setup", label: t("inventory.setup") });
    return next;
  }, [materialAny, movementRead, serialRead, operations, materialRead, counts, t]);
  const [tab, setTab] = useState<TabId | null>(null);
  const active = tab && tabs.some((entry) => entry.id === tab) ? tab : tabs[0]?.id ?? "setup";

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap gap-2" role="tablist" aria-label={t("inventory.title")}>
        {tabs.map((entry) => (
          <button key={entry.id} type="button" role="tab" aria-selected={active === entry.id}
            className={`control ${active === entry.id ? "bg-sky-100" : ""}`}
            onClick={() => setTab(entry.id)}>{entry.label}</button>
        ))}
      </div>
      {needsChoices && (
        <>
          <ErrorAlert message={items.error?.message} onRetry={() => void items.refetch()} />
          <ErrorAlert message={sites.error?.message} onRetry={() => void sites.refetch()} />
        </>
      )}

      {active === "requests" && materialAny && (
        <MaterialRequests tenantId={tenantId} {...options} view="requests"
          itemLabel={itemFallback} locationLabel={locationFallback} />
      )}
      {active === "materials" && materialRead && (
        <MaterialRequests tenantId={tenantId} {...options} view="materials"
          itemLabel={itemFallback} locationLabel={locationFallback} />
      )}
      {active === "stock" && (
        <div className="space-y-5">
          {operations && (
            <div className="flex justify-end">
              <button className="control" type="button" onClick={() => setStockOpen(true)}>{t("inventory.recordStock")}</button>
            </div>
          )}
          {movementRead && (
            <>
              <InventoryTable tenantId={tenantId} title={t("inventory.lowStock")} resource="low-stock" load={listLowStockBalances} columns={[
                { id: "itemLabel", header: t("common.item"), cell: ({ row }) => itemName(row.original, itemFallback) },
                { id: "locationLabel", header: t("common.location"), cell: ({ row }) => locationName(row.original, locationFallback) },
                { accessorKey: "quantityOnHand", header: t("inventory.onHand") },
              ]} />
              <InventoryTable tenantId={tenantId} title={t("inventory.balances")} resource="balances" load={listStockBalances} columns={[
                { id: "itemLabel", header: t("common.item"), cell: ({ row }) => itemName(row.original, itemFallback) },
                { id: "locationLabel", header: t("common.location"), cell: ({ row }) => locationName(row.original, locationFallback) },
                { accessorKey: "quantityOnHand", header: t("inventory.onHand") },
              ]} />
              <InventoryTable tenantId={tenantId} title={t("inventory.recentMovements")} resource="movements" load={listStockMovements} columns={[
                { accessorKey: "createdAt", header: t("common.when"), cell: ({ row }) => formatDateTime(row.original.createdAt) },
                { accessorKey: "movementType", header: t("inventory.movement") }, { accessorKey: "quantity", header: t("common.quantity") },
                { id: "itemLabel", header: t("common.item"), cell: ({ row }) => itemName(row.original, itemFallback) },
                { id: "locationLabel", header: t("common.location"), cell: ({ row }) => locationName(row.original, locationFallback) },
                { accessorKey: "referenceNumber", header: t("common.reference") },
              ]} />
            </>
          )}
          {serialRead && (
            <InventoryTable tenantId={tenantId} title={t("inventory.serializedUnits")} resource="serials" search
              load={(id, page, size, q) => listSerialUnits(id, page, size, { q })} columns={[
                { accessorKey: "serialNumber", header: t("inventory.serialNumber") },
                { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
                { accessorKey: "stockLocationId", header: t("common.location"),
                  cell: ({ row }) => row.original.stockLocationId ? locationFallback(row.original.stockLocationId) : "—" },
                { accessorKey: "deviceSerial", header: t("inventory.device"),
                  cell: ({ row }) => row.original.deviceSerial ?? "—" },
              ]} />
          )}
        </div>
      )}
      {active === "counts" && counts && (
        <StockCounts tenantId={tenantId} {...options} filter=""
          manage={canManageCounts}
          approve={can(Permission.inventoryStockCountApprove)} />
      )}
      {active === "setup" && (
        <div className="space-y-5">
          <div className="flex flex-wrap justify-end gap-2">
            {canManageItem && <button className="control" type="button" onClick={() => setSetupOpen("item")}>{t("inventory.newItem")}</button>}
            {canManageLocation && <button className="control" type="button" onClick={() => setSetupOpen("location")}>{t("inventory.newLocation")}</button>}
          </div>
          <InventoryTable tenantId={tenantId} title={t("inventory.items")} resource="items" load={listInventoryItems} search columns={[
            { accessorKey: "itemCode", header: t("common.code") }, { accessorKey: "name", header: t("common.name") },
            { accessorKey: "category", header: t("inventory.category") }, { accessorKey: "unitOfMeasure", header: t("inventory.unit") },
            { accessorKey: "tracksSerial", header: t("inventory.tracking"), cell: ({ row }) => row.original.tracksSerial ? t("inventory.serial") : t("common.quantity") },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            ...(canManageItem ? [{
              id: "edit", header: "", cell: ({ row }: { row: { original: InventoryItem } }) => (
                <button className="text-sky-800 hover:underline" onClick={() => setEditItem(row.original)}>{t("common.edit")}</button>
              ),
            }] : []),
          ]} />
          {locations && <InventoryTable tenantId={tenantId} title={t("inventory.locations")} resource="locations" load={listStockLocations} search columns={[
            { accessorKey: "code", header: t("common.code") }, { accessorKey: "name", header: t("common.name") },
            { accessorKey: "organizationUnitId", header: t("common.organizationUnit"), cell: ({ row }) => unitLabel(row.original.organizationUnitId) },
            { accessorKey: "status", header: t("common.status"), cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            ...(canManageLocation ? [{
              id: "edit", header: "", cell: ({ row }: { row: { original: StockLocation } }) => (
                <button className="text-sky-800 hover:underline" onClick={() => setEditLocation(row.original)}>{t("common.edit")}</button>
              ),
            }] : []),
          ]} />}
        </div>
      )}

      {stockOpen && operations && (
        <DetailDrawer open title={t("inventory.recordStock")} onClose={() => setStockOpen(false)}>
          <StockOperations tenantId={tenantId} {...options}
            move={can(Permission.inventoryMovementManage)} serial={can(Permission.inventorySerialManage)} />
        </DetailDrawer>
      )}
      {setupOpen === "item" && canManageItem && (
        <DetailDrawer open title={t("inventory.newItem")} onClose={() => setSetupOpen(null)}>
          <ItemRegistration tenantId={tenantId} />
        </DetailDrawer>
      )}
      {setupOpen === "location" && canManageLocation && (
        <DetailDrawer open title={t("inventory.newLocation")} onClose={() => setSetupOpen(null)}>
          <LocationRegistration tenantId={tenantId} />
        </DetailDrawer>
      )}
      {editItem && <EditInventoryItem tenantId={tenantId} item={editItem} onClose={() => setEditItem(null)} />}
      {editLocation && <EditStockLocation tenantId={tenantId} location={editLocation} onClose={() => setEditLocation(null)} />}
    </div>
  );
}
