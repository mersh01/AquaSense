"use client";

import {
  listInventoryItems,
  listSerialUnits,
  approveStockCountLine,
  rejectStockCountLine,
  createStockCountSession,
  getStockCountSession,
  listStockBalances,
  listStockLocations,
  listStockMovements,
  recordStockAdjustment,
  recordStockIssue,
  recordStockReceipt,
  recordStockTransfer,
  receiveSerialUnit,
  submitStockCountSession,
  upsertStockCountLine,
  type InventoryItem,
  type StockCountLine,
  type SerialUnit,
  type StockLocation,
  type StockMovement,
} from "@/lib/api/inventory";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useMemo, useState } from "react";

export default function InventoryAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [canManageMovement, setCanManageMovement] = useState(false);
  const [canManageSerial, setCanManageSerial] = useState(false);
  const [canManageStockCount, setCanManageStockCount] = useState(false);
  const [canApproveStockCount, setCanApproveStockCount] = useState(false);
  const [items, setItems] = useState<InventoryItem[]>([]);
  const [locations, setLocations] = useState<StockLocation[]>([]);
  const [serials, setSerials] = useState<SerialUnit[]>([]);
  const [balances, setBalances] = useState<
    { inventoryItemId: string; stockLocationId: string; quantityOnHand: string }[]
  >([]);
  const [movements, setMovements] = useState<StockMovement[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);

  const [moveItemId, setMoveItemId] = useState("");
  const [moveLocationId, setMoveLocationId] = useState("");
  const [moveQuantity, setMoveQuantity] = useState("1");
  const [moveReference, setMoveReference] = useState("");
  const [moveNotes, setMoveNotes] = useState("");

  const [serialItemId, setSerialItemId] = useState("");
  const [serialLocationId, setSerialLocationId] = useState("");
  const [serialNumber, setSerialNumber] = useState("");
  const [serialReference, setSerialReference] = useState("");

  const [transferItemId, setTransferItemId] = useState("");
  const [transferFromId, setTransferFromId] = useState("");
  const [transferToId, setTransferToId] = useState("");
  const [transferQuantity, setTransferQuantity] = useState("1");
  const [transferReference, setTransferReference] = useState("");

  const [adjItemId, setAdjItemId] = useState("");
  const [adjLocationId, setAdjLocationId] = useState("");
  const [adjQuantity, setAdjQuantity] = useState("1");
  const [adjIncrease, setAdjIncrease] = useState(true);
  const [adjReference, setAdjReference] = useState("");

  const [countLocationId, setCountLocationId] = useState("");
  const [activeCountSessionId, setActiveCountSessionId] = useState<string | null>(null);
  const [countItemId, setCountItemId] = useState("");
  const [countQuantity, setCountQuantity] = useState("0");
  const [countLines, setCountLines] = useState<StockCountLine[]>([]);
  const [countSessionStatus, setCountSessionStatus] = useState<string | null>(null);

  const quantityItems = useMemo(() => items.filter((item) => !item.tracksSerial), [items]);
  const serialTrackedItems = useMemo(() => items.filter((item) => item.tracksSerial), [items]);

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const codes = permissions?.permissionCodes ?? [];
      const canRead =
        permissions === null || hasPermission(codes, Permission.inventoryItemRead);
      setVisible(canRead);
      setCanManageMovement(
        permissions === null || hasPermission(codes, Permission.inventoryMovementManage),
      );
      setCanManageSerial(
        permissions === null || hasPermission(codes, Permission.inventorySerialManage),
      );
      setCanManageStockCount(
        permissions === null || hasPermission(codes, Permission.inventoryStockCountManage),
      );
      setCanApproveStockCount(
        permissions === null || hasPermission(codes, Permission.inventoryStockCountApprove),
      );
      if (!canRead) {
        return;
      }
      const canReadLocations =
        permissions === null || hasPermission(codes, Permission.inventoryLocationRead);
      const [itemPage, serialPage, balancePage, movementPage, locationPage] = await Promise.all([
        listInventoryItems(activeTenantId),
        listSerialUnits(activeTenantId),
        listStockBalances(activeTenantId),
        listStockMovements(activeTenantId, 0, 15).catch(() => ({ content: [] })),
        canReadLocations
          ? listStockLocations(activeTenantId)
          : Promise.resolve({ content: [] as StockLocation[] }),
      ]);
      setItems(itemPage.content);
      setSerials(serialPage.content);
      setBalances(balancePage.content);
      setMovements(movementPage.content);
      setLocations(locationPage.content);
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

  async function submitMovement(kind: "receipt" | "issue") {
    if (!tenantId || !moveItemId || !moveLocationId || !moveQuantity.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const payload = {
        inventoryItemId: moveItemId,
        stockLocationId: moveLocationId,
        quantity: moveQuantity.trim(),
        referenceNumber: moveReference.trim() || undefined,
        notes: moveNotes.trim() || undefined,
      };
      if (kind === "receipt") {
        await recordStockReceipt(tenantId, payload);
      } else {
        await recordStockIssue(tenantId, payload);
      }
      setMoveReference("");
      setMoveNotes("");
      await load(tenantId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Movement failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function submitTransfer() {
    if (
      !tenantId ||
      !transferItemId ||
      !transferFromId ||
      !transferToId ||
      !transferQuantity.trim()
    ) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await recordStockTransfer(tenantId, {
        inventoryItemId: transferItemId,
        fromLocationId: transferFromId,
        toLocationId: transferToId,
        quantity: transferQuantity.trim(),
        referenceNumber: transferReference.trim() || undefined,
      });
      setTransferReference("");
      await load(tenantId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Transfer failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function submitAdjustment() {
    if (!tenantId || !adjItemId || !adjLocationId || !adjQuantity.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await recordStockAdjustment(tenantId, {
        inventoryItemId: adjItemId,
        stockLocationId: adjLocationId,
        quantity: adjQuantity.trim(),
        increase: adjIncrease,
        referenceNumber: adjReference.trim() || undefined,
      });
      setAdjReference("");
      await load(tenantId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Adjustment failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function refreshCountSession(tenant: string, sessionId: string) {
    const detail = await getStockCountSession(tenant, sessionId);
    setCountLines(detail.lines);
    setCountSessionStatus(detail.session.status);
  }

  async function startStockCount() {
    if (!tenantId || !countLocationId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const session = await createStockCountSession(tenantId, countLocationId);
      setActiveCountSessionId(session.id);
      await refreshCountSession(tenantId, session.id);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Stock count start failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function addCountLine() {
    if (!tenantId || !activeCountSessionId || !countItemId || !countQuantity.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await upsertStockCountLine(
        tenantId,
        activeCountSessionId,
        countItemId,
        countQuantity.trim(),
      );
      await refreshCountSession(tenantId, activeCountSessionId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Count line failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function submitCountForApproval() {
    if (!tenantId || !activeCountSessionId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await submitStockCountSession(tenantId, activeCountSessionId);
      await refreshCountSession(tenantId, activeCountSessionId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Submit count failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function rejectCountLine(lineId: string) {
    if (!tenantId || !activeCountSessionId) {
      return;
    }
    const reason = window.prompt("Rejection reason");
    if (!reason?.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await rejectStockCountLine(tenantId, activeCountSessionId, lineId, reason.trim());
      await refreshCountSession(tenantId, activeCountSessionId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Reject variance failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function approveCountLine(lineId: string) {
    if (!tenantId || !activeCountSessionId) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await approveStockCountLine(tenantId, activeCountSessionId, lineId);
      await refreshCountSession(tenantId, activeCountSessionId);
      await load(tenantId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Approve variance failed");
    } finally {
      setSubmitting(false);
    }
  }

  async function submitSerialReceive(event: React.FormEvent) {
    event.preventDefault();
    if (!tenantId || !serialItemId || !serialLocationId || !serialNumber.trim()) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      await receiveSerialUnit(tenantId, {
        inventoryItemId: serialItemId,
        stockLocationId: serialLocationId,
        serialNumber: serialNumber.trim(),
        referenceNumber: serialReference.trim() || undefined,
      });
      setSerialNumber("");
      setSerialReference("");
      await load(tenantId);
    } catch (submitError) {
      setError(submitError instanceof Error ? submitError.message : "Serial receive failed");
    } finally {
      setSubmitting(false);
    }
  }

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
          Catalog items, stock movements, balances, and serialized meter stock for the selected tenant.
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

      {tenantId && !loading && canManageMovement && quantityItems.length > 0 && locations.length > 0 ? (
        <section className="space-y-3 rounded-lg border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Stock receipt / issue</h2>
          <p className="text-sm text-slate-600">Quantity-tracked items only (serial-tracked items use serial receive).</p>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <label className="block text-sm">
              <span className="text-slate-600">Item</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={moveItemId}
                onChange={(e) => setMoveItemId(e.target.value)}
              >
                <option value="">Select…</option>
                {quantityItems.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.itemCode} — {item.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Location</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={moveLocationId}
                onChange={(e) => setMoveLocationId(e.target.value)}
              >
                <option value="">Select…</option>
                {locations.map((loc) => (
                  <option key={loc.id} value={loc.id}>
                    {loc.code} — {loc.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Quantity</span>
              <input
                type="text"
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={moveQuantity}
                onChange={(e) => setMoveQuantity(e.target.value)}
              />
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Reference (optional)</span>
              <input
                type="text"
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={moveReference}
                onChange={(e) => setMoveReference(e.target.value)}
              />
            </label>
            <label className="block text-sm sm:col-span-3">
              <span className="text-slate-600">Notes (optional)</span>
              <input
                type="text"
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={moveNotes}
                onChange={(e) => setMoveNotes(e.target.value)}
              />
            </label>
          </div>
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              disabled={submitting}
              className="rounded bg-emerald-700 px-3 py-1.5 text-sm text-white hover:bg-emerald-800 disabled:opacity-50"
              onClick={() => void submitMovement("receipt")}
            >
              Record receipt
            </button>
            <button
              type="button"
              disabled={submitting}
              className="rounded bg-amber-700 px-3 py-1.5 text-sm text-white hover:bg-amber-800 disabled:opacity-50"
              onClick={() => void submitMovement("issue")}
            >
              Record issue
            </button>
          </div>
        </section>
      ) : null}

      {tenantId && !loading && canManageMovement && quantityItems.length > 0 && locations.length > 1 ? (
        <section className="space-y-3 rounded-lg border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Stock transfer</h2>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <label className="block text-sm">
              <span className="text-slate-600">Item</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={transferItemId}
                onChange={(e) => setTransferItemId(e.target.value)}
              >
                <option value="">Select…</option>
                {quantityItems.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.itemCode}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">From location</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={transferFromId}
                onChange={(e) => setTransferFromId(e.target.value)}
              >
                <option value="">Select…</option>
                {locations.map((loc) => (
                  <option key={loc.id} value={loc.id}>
                    {loc.code}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">To location</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={transferToId}
                onChange={(e) => setTransferToId(e.target.value)}
              >
                <option value="">Select…</option>
                {locations.map((loc) => (
                  <option key={loc.id} value={loc.id}>
                    {loc.code}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Quantity</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={transferQuantity}
                onChange={(e) => setTransferQuantity(e.target.value)}
              />
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Reference (optional)</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={transferReference}
                onChange={(e) => setTransferReference(e.target.value)}
              />
            </label>
          </div>
          <button
            type="button"
            disabled={submitting}
            className="rounded bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-900 disabled:opacity-50"
            onClick={() => void submitTransfer()}
          >
            Record transfer
          </button>
        </section>
      ) : null}

      {tenantId && !loading && canManageMovement && quantityItems.length > 0 && locations.length > 0 ? (
        <section className="space-y-3 rounded-lg border border-amber-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Stock adjustment</h2>
          <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
            <label className="block text-sm">
              <span className="text-slate-600">Item</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={adjItemId}
                onChange={(e) => setAdjItemId(e.target.value)}
              >
                <option value="">Select…</option>
                {quantityItems.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.itemCode}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Location</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={adjLocationId}
                onChange={(e) => setAdjLocationId(e.target.value)}
              >
                <option value="">Select…</option>
                {locations.map((loc) => (
                  <option key={loc.id} value={loc.id}>
                    {loc.code}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Quantity</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={adjQuantity}
                onChange={(e) => setAdjQuantity(e.target.value)}
              />
            </label>
            <label className="flex items-center gap-2 text-sm sm:col-span-3">
              <input
                type="checkbox"
                checked={adjIncrease}
                onChange={(e) => setAdjIncrease(e.target.checked)}
              />
              Increase on hand (uncheck to decrease)
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Reference (optional)</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={adjReference}
                onChange={(e) => setAdjReference(e.target.value)}
              />
            </label>
          </div>
          <button
            type="button"
            disabled={submitting}
            className="rounded bg-amber-700 px-3 py-1.5 text-sm text-white hover:bg-amber-800 disabled:opacity-50"
            onClick={() => void submitAdjustment()}
          >
            Record adjustment
          </button>
        </section>
      ) : null}

      {tenantId && !loading && canManageStockCount && quantityItems.length > 0 && locations.length > 0 ? (
        <section className="space-y-3 rounded-lg border border-teal-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Stock count</h2>
          <p className="text-sm text-slate-600">
            Create a session, enter counted quantities, submit for review, then approve variances (approver must differ from session creator in production).
          </p>
          {!activeCountSessionId ? (
            <div className="flex flex-wrap items-end gap-3">
              <label className="block text-sm">
                <span className="text-slate-600">Location</span>
                <select
                  className="mt-1 w-full min-w-[12rem] rounded border border-slate-300 px-2 py-1.5"
                  value={countLocationId}
                  onChange={(e) => setCountLocationId(e.target.value)}
                >
                  <option value="">Select…</option>
                  {locations.map((loc) => (
                    <option key={loc.id} value={loc.id}>
                      {loc.code} — {loc.name}
                    </option>
                  ))}
                </select>
              </label>
              <button
                type="button"
                disabled={submitting || !countLocationId}
                className="rounded bg-teal-700 px-3 py-1.5 text-sm text-white hover:bg-teal-800 disabled:opacity-50"
                onClick={() => void startStockCount()}
              >
                Start count session
              </button>
            </div>
          ) : (
            <div className="space-y-3">
              <p className="font-mono text-xs text-slate-600">
                Session {activeCountSessionId.slice(0, 8)}… · status {countSessionStatus ?? "—"}
              </p>
              {countSessionStatus === "OPEN" || countSessionStatus === "SUBMITTED" ? (
                <>
                  <div className="grid gap-3 sm:grid-cols-3">
                    <label className="block text-sm">
                      <span className="text-slate-600">Item</span>
                      <select
                        className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                        value={countItemId}
                        onChange={(e) => setCountItemId(e.target.value)}
                      >
                        <option value="">Select…</option>
                        {quantityItems.map((item) => (
                          <option key={item.id} value={item.id}>
                            {item.itemCode}
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="block text-sm">
                      <span className="text-slate-600">Counted qty</span>
                      <input
                        className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                        value={countQuantity}
                        onChange={(e) => setCountQuantity(e.target.value)}
                      />
                    </label>
                    <div className="flex items-end">
                      <button
                        type="button"
                        disabled={submitting}
                        className="rounded bg-teal-700 px-3 py-1.5 text-sm text-white hover:bg-teal-800 disabled:opacity-50"
                        onClick={() => void addCountLine()}
                      >
                        Save line
                      </button>
                    </div>
                  </div>
                  {countSessionStatus === "OPEN" ? (
                    <button
                      type="button"
                      disabled={submitting || countLines.length === 0}
                      className="rounded bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-900 disabled:opacity-50"
                      onClick={() => void submitCountForApproval()}
                    >
                      Submit for approval
                    </button>
                  ) : null}
                </>
              ) : null}
              {countLines.length > 0 ? (
                <ul className="space-y-2 text-sm">
                  {countLines.map((line) => (
                    <li
                      key={line.id}
                      className="flex flex-wrap items-center justify-between gap-2 rounded border border-slate-100 px-2 py-1"
                    >
                      <span className="font-mono text-xs">
                        item {line.inventoryItemId.slice(0, 8)}… system {line.systemQuantityOnHand}{" "}
                        counted {line.countedQuantity} variance {line.varianceQuantity} ·{" "}
                        {line.lineStatus}
                      </span>
                      {canApproveStockCount &&
                      countSessionStatus === "SUBMITTED" &&
                      line.lineStatus === "PENDING" ? (
                        <span className="flex gap-1">
                          <button
                            type="button"
                            disabled={submitting}
                            className="rounded bg-emerald-700 px-2 py-1 text-xs text-white hover:bg-emerald-800 disabled:opacity-50"
                            onClick={() => void approveCountLine(line.id)}
                          >
                            Approve
                          </button>
                          <button
                            type="button"
                            disabled={submitting}
                            className="rounded bg-red-700 px-2 py-1 text-xs text-white hover:bg-red-800 disabled:opacity-50"
                            onClick={() => void rejectCountLine(line.id)}
                          >
                            Reject
                          </button>
                        </span>
                      ) : null}
                    </li>
                  ))}
                </ul>
              ) : null}
              {countSessionStatus === "CLOSED" ? (
                <button
                  type="button"
                  className="text-sm text-teal-800 underline"
                  onClick={() => {
                    setActiveCountSessionId(null);
                    setCountLines([]);
                    setCountSessionStatus(null);
                  }}
                >
                  Start another count
                </button>
              ) : null}
            </div>
          )}
        </section>
      ) : null}

      {tenantId && !loading && canManageSerial && serialTrackedItems.length > 0 && locations.length > 0 ? (
        <form
          onSubmit={submitSerialReceive}
          className="space-y-3 rounded-lg border border-indigo-200 p-4"
        >
          <h2 className="text-lg font-medium text-slate-800">Receive serialized unit</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-sm">
              <span className="text-slate-600">Serial-tracked item</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={serialItemId}
                onChange={(e) => setSerialItemId(e.target.value)}
                required
              >
                <option value="">Select…</option>
                {serialTrackedItems.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.itemCode} — {item.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Location</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={serialLocationId}
                onChange={(e) => setSerialLocationId(e.target.value)}
                required
              >
                <option value="">Select…</option>
                {locations.map((loc) => (
                  <option key={loc.id} value={loc.id}>
                    {loc.code} — {loc.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Serial number</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5 font-mono text-sm"
                value={serialNumber}
                onChange={(e) => setSerialNumber(e.target.value)}
                required
              />
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Reference (optional)</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={serialReference}
                onChange={(e) => setSerialReference(e.target.value)}
              />
            </label>
          </div>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-indigo-700 px-3 py-1.5 text-sm text-white hover:bg-indigo-800 disabled:opacity-50"
          >
            {submitting ? "Saving…" : "Receive serial"}
          </button>
        </form>
      ) : null}

      {tenantId && !loading ? (
        <>
          {movements.length > 0 ? (
            <section className="space-y-2">
              <h2 className="text-lg font-medium text-slate-800">Recent movements</h2>
              <ul className="space-y-1 text-xs text-slate-700">
                {movements.map((m) => (
                  <li key={m.id} className="font-mono">
                    {m.createdAt} · {m.movementType} · qty {m.quantity} · item{" "}
                    {m.inventoryItemId.slice(0, 8)}…
                  </li>
                ))}
              </ul>
            </section>
          ) : null}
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
                      <td className="px-3 py-2 font-mono text-xs">{row.deviceId ?? "—"}</td>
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