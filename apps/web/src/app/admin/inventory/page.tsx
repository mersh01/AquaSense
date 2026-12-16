"use client";

import {
  listInventoryItems,
  listSerialUnits,
  listStockBalances,
  type InventoryItem,
  type SerialUnit,
} from "@/lib/api/inventory";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function InventoryAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [items, setItems] = useState<InventoryItem[]>([]);
  const [serials, setSerials] = useState<SerialUnit[]>([]);
  const [balances, setBalances] = useState<
    { inventoryItemId: string; stockLocationId: string; quantityOnHand: string }[]
  >([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const canRead =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.inventoryItemRead);
      setVisible(canRead);
      if (!canRead) {
        return;
      }
      const [itemPage, serialPage, balancePage] = await Promise.all([
        listInventoryItems(activeTenantId),
        listSerialUnits(activeTenantId),
        listStockBalances(activeTenantId),
      ]);
      setItems(itemPage.content);
      setSerials(serialPage.content);
      setBalances(balancePage.content);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Failed to load inventory");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const sync = () => {
      const id = getDevTenantId();
      setTenantId(id);
      if (id) {
        void load(id);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  if (!visible) {
    return (
      <p className="text-sm text-slate-600">You do not have permission to view inventory.</p>
    );
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Inventory</h1>
        <p className="mt-1 text-sm text-slate-600">
          Catalog items, on-hand balances, and serialized meter stock for the selected tenant.
        </p>
      </div>
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header to load inventory.</p>
      ) : null}
      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}
      {tenantId && !loading ? (
        <>
          <section className="space-y-2">
            <h2 className="text-lg font-medium text-slate-800">Items</h2>
            <div className="overflow-x-auto rounded border border-slate-200">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th className="px-3 py-2">Code</th>
                    <th className="px-3 py-2">Name</th>
                    <th className="px-3 py-2">Category</th>
                    <th className="px-3 py-2">Serial</th>
                    <th className="px-3 py-2">Status</th>
                  </tr>
                </thead>
                <tbody>
                  {items.map((row) => (
                    <tr key={row.id} className="border-t border-slate-100">
                      <td className="px-3 py-2 font-mono text-xs">{row.itemCode}</td>
                      <td className="px-3 py-2">{row.name}</td>
                      <td className="px-3 py-2">{row.category}</td>
                      <td className="px-3 py-2">{row.tracksSerial ? "Yes" : "No"}</td>
                      <td className="px-3 py-2">{row.status}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {items.length === 0 ? (
              <p className="text-sm text-slate-500">No inventory items yet.</p>
            ) : null}
          </section>
          <section className="space-y-2">
            <h2 className="text-lg font-medium text-slate-800">Balances</h2>
            <ul className="space-y-1 text-sm text-slate-700">
              {balances.map((b) => (
                <li key={`${b.inventoryItemId}-${b.stockLocationId}`} className="font-mono text-xs">
                  item {b.inventoryItemId.slice(0, 8)}… @ location {b.stockLocationId.slice(0, 8)}… ={" "}
                  {b.quantityOnHand}
                </li>
              ))}
            </ul>
            {balances.length === 0 ? (
              <p className="text-sm text-slate-500">No stock on hand recorded yet.</p>
            ) : null}
          </section>
          <section className="space-y-2">
            <h2 className="text-lg font-medium text-slate-800">Serialized units</h2>
            <div className="overflow-x-auto rounded border border-slate-200">
              <table className="min-w-full text-left text-sm">
                <thead className="bg-slate-50 text-slate-600">
                  <tr>
                    <th className="px-3 py-2">Serial</th>
                    <th className="px-3 py-2">Status</th>
                    <th className="px-3 py-2">Device</th>
                  </tr>
                </thead>
                <tbody>
                  {serials.map((row) => (
                    <tr key={row.id} className="border-t border-slate-100">
                      <td className="px-3 py-2 font-mono text-xs">{row.serialNumber}</td>
                      <td className="px-3 py-2">{row.status}</td>
                      <td className="px-3 py-2 font-mono text-xs">
                        {row.deviceId ?? "—"}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            {serials.length === 0 ? (
              <p className="text-sm text-slate-500">No serialized units yet.</p>
            ) : null}
          </section>
        </>
      ) : null}
    </div>
  );
}