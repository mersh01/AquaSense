"use client";

import { listInventoryItems, listStockLocations, type InventoryItem, type StockLocation } from "@/lib/api/inventory";
import {
  assignWorkOrderTechnician,
  getWorkOrder,
  listAssignableTechnicians,
  listWorkOrderEvidence,
  listWorkOrderStatusHistory,
  recordWorkOrderEvidence,
  updateWorkOrderSiteLocation,
  updateWorkOrderStatus,
  type AssignableTechnician,
  type WorkOrder,
  type WorkOrderEvidence,
  type WorkOrderStatusHistoryEntry,
} from "@/lib/api/maintenance";
import { syncWorkOrderToMap } from "@/lib/api/gis";
import { uploadTenantFile } from "@/lib/api/files";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";

const WORK_ORDER_STATUSES = [
  "SCHEDULED",
  "ASSIGNED",
  "IN_PROGRESS",
  "COMPLETED",
  "CANCELLED",
] as const;

export default function WorkOrderDetailPage() {
  const params = useParams<{ id: string }>();
  const workOrderId = params.id;

  const [tenantId, setTenantId] = useState<string | null>(null);
  const [canManage, setCanManage] = useState(false);
  const [canSyncMap, setCanSyncMap] = useState(false);
  const [siteLat, setSiteLat] = useState("");
  const [siteLon, setSiteLon] = useState("");
  const [workOrder, setWorkOrder] = useState<WorkOrder | null>(null);
  const [history, setHistory] = useState<WorkOrderStatusHistoryEntry[]>([]);
  const [newStatus, setNewStatus] = useState<string>("IN_PROGRESS");
  const [statusNotes, setStatusNotes] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [technicians, setTechnicians] = useState<AssignableTechnician[]>([]);
  const [selectedTechnician, setSelectedTechnician] = useState("");
  const [assignNotes, setAssignNotes] = useState("");
  const [evidence, setEvidence] = useState<WorkOrderEvidence[]>([]);
  const [inventoryItems, setInventoryItems] = useState<InventoryItem[]>([]);
  const [stockLocations, setStockLocations] = useState<StockLocation[]>([]);
  const [inspectionNotes, setInspectionNotes] = useState("");
  const [installationDetails, setInstallationDetails] = useState("");
  const [photoUri, setPhotoUri] = useState("");
  const [partItemId, setPartItemId] = useState("");
  const [partLocationId, setPartLocationId] = useState("");
  const [partQuantity, setPartQuantity] = useState("1");

  const load = useCallback(
    async (activeTenantId: string) => {
      setLoading(true);
      setError(null);
      try {
        const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
        const canRead =
          permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderRead);
        if (!canRead) {
          setError("You do not have permission to view this work order.");
          return;
        }
        const manage =
          permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderManage);
        setCanManage(manage);
        setCanSyncMap(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.gisAssetManage),
        );
        const [order, hist, evidenceRows] = await Promise.all([
          getWorkOrder(activeTenantId, workOrderId),
          listWorkOrderStatusHistory(activeTenantId, workOrderId),
          listWorkOrderEvidence(activeTenantId, workOrderId).catch(() => []),
        ]);
        setWorkOrder(order);
        setHistory(hist);
        setEvidence(evidenceRows);
        setNewStatus(order.status);
        setSiteLat(order.siteLatitude != null ? String(order.siteLatitude) : "");
        setSiteLon(order.siteLongitude != null ? String(order.siteLongitude) : "");
        if (manage) {
          const [itemPage, locationPage, candidates] = await Promise.all([
            listInventoryItems(activeTenantId),
            listStockLocations(activeTenantId),
            order.organizationUnitId
              ? listAssignableTechnicians(activeTenantId, order.organizationUnitId)
              : Promise.resolve([]),
          ]);
          setInventoryItems(itemPage.content.filter((i) => !i.tracksSerial));
          setStockLocations(locationPage.content);
          setTechnicians(candidates);
        }
      } catch (loadError) {
        setError(loadError instanceof Error ? loadError.message : "Failed to load work order");
      } finally {
        setLoading(false);
      }
    },
    [workOrderId],
  );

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

  async function onSubmitStatus(event: React.FormEvent) {
    event.preventDefault();
    if (!tenantId || !canManage) {
      return;
    }
    setSubmitting(true);
    setError(null);
    try {
      const updated = await updateWorkOrderStatus(
        tenantId,
        workOrderId,
        newStatus,
        statusNotes,
      );
      setWorkOrder(updated);
      const hist = await listWorkOrderStatusHistory(tenantId, workOrderId);
      setHistory(hist);
      setStatusNotes("");
    } catch (submitError) {
      setError(
        submitError instanceof Error ? submitError.message : "Failed to update work order status",
      );
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div className="space-y-6">
      <div>
        <Link href="/admin/maintenance" className="text-sm text-sky-700 hover:underline">
          ← Maintenance
        </Link>
        <h1 className="mt-2 text-2xl font-semibold text-slate-900">Work order</h1>
        <p className="mt-1 font-mono text-sm text-slate-600">{workOrderId}</p>
      </div>
      {!tenantId ? (
        <p className="text-sm text-amber-700">Select a tenant to view this work order.</p>
      ) : null}
      {error ? <p className="text-sm text-red-600">{error}</p> : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      {workOrder ? (
        <dl className="grid gap-2 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-slate-500">Status</dt>
            <dd className="font-medium text-slate-900">{workOrder.status}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Request</dt>
            <dd className="font-mono text-xs">{workOrder.maintenanceRequestId}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Assigned to</dt>
            <dd className="font-mono text-xs">{workOrder.assignedTo ?? "—"}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Organization unit</dt>
            <dd className="font-mono text-xs">{workOrder.organizationUnitId ?? "—"}</dd>
          </div>
          {workOrder.notes ? (
            <div className="sm:col-span-2">
              <dt className="text-slate-500">Notes</dt>
              <dd className="text-slate-800">{workOrder.notes}</dd>
            </div>
          ) : null}
        </dl>
      ) : null}

      {canManage && tenantId && workOrder ? (
        <section className="rounded-md border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Site location (map sync)</h2>
          <p className="mt-1 text-sm text-slate-500">
            Field site coordinates; saving auto-syncs the map when you have gis.asset.manage, or use Sync to map
            manually.
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <label className="text-sm text-slate-600">
              Latitude
              <input
                type="text"
                value={siteLat}
                onChange={(e) => setSiteLat(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <label className="text-sm text-slate-600">
              Longitude
              <input
                type="text"
                value={siteLon}
                onChange={(e) => setSiteLon(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <button
              type="button"
              className="rounded-md bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-900"
              onClick={() => {
                const lat = Number.parseFloat(siteLat);
                const lon = Number.parseFloat(siteLon);
                if (Number.isNaN(lat) || Number.isNaN(lon)) {
                  setError("Site latitude and longitude must be valid numbers");
                  return;
                }
                void updateWorkOrderSiteLocation(tenantId, workOrderId, {
                  latitude: lat,
                  longitude: lon,
                  locationSource: "FIELD_SURVEY",
                })
                  .then((updated) => {
                    setWorkOrder(updated);
                    setError(null);
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Site location save failed"),
                  );
              }}
            >
              Save location
            </button>
            {canSyncMap ? (
              <button
                type="button"
                className="rounded-md bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800"
                onClick={() => {
                  void syncWorkOrderToMap(tenantId, workOrderId).catch((err) =>
                    setError(err instanceof Error ? err.message : "Map sync failed"),
                  );
                }}
              >
                Sync to map
              </button>
            ) : null}
          </div>
        </section>
      ) : null}

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Field evidence</h2>
        {evidence.length === 0 ? (
          <p className="text-sm text-slate-500">No field evidence recorded yet.</p>
        ) : (
          <ul className="space-y-3 text-sm">
            {evidence.map((row) => (
              <li key={row.id} className="rounded border border-slate-100 p-3">
                <p className="text-xs text-slate-500">{new Date(row.recordedAt).toLocaleString()}</p>
                {row.inspectionNotes ? <p className="mt-1">{row.inspectionNotes}</p> : null}
                {row.installationDetails ? (
                  <p className="mt-1 text-slate-600">{row.installationDetails}</p>
                ) : null}
                {row.photos.length > 0 ? (
                  <ul className="mt-2 text-xs font-mono text-indigo-800">
                    {row.photos.map((p) => (
                      <li key={p.id}>{p.storageUri}</li>
                    ))}
                  </ul>
                ) : null}
                {row.partsUsed.length > 0 ? (
                  <p className="mt-2 text-xs text-slate-600">
                    Parts issued: {row.partsUsed.length} (movement IDs recorded)
                  </p>
                ) : null}
              </li>
            ))}
          </ul>
        )}
      </section>

      {canManage && tenantId ? (
        <form
          className="max-w-lg space-y-3 rounded-lg border border-violet-200 p-4"
          onSubmit={(event) => {
            event.preventDefault();
            setSubmitting(true);
            void recordWorkOrderEvidence(tenantId, workOrderId, {
              inspectionNotes: inspectionNotes.trim() || undefined,
              installationDetails: installationDetails.trim() || undefined,
              photos: photoUri.trim()
                ? [{ storageUri: photoUri.trim(), caption: "Field photo" }]
                : undefined,
              partsUsed:
                partItemId && partLocationId && partQuantity.trim()
                  ? [
                      {
                        inventoryItemId: partItemId,
                        stockLocationId: partLocationId,
                        quantity: partQuantity.trim(),
                      },
                    ]
                  : undefined,
            })
              .then(() => listWorkOrderEvidence(tenantId, workOrderId))
              .then(setEvidence)
              .then(() => {
                setInspectionNotes("");
                setInstallationDetails("");
                setPhotoUri("");
              })
              .catch((submitError) =>
                setError(
                  submitError instanceof Error ? submitError.message : "Failed to record evidence",
                ),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">Record field evidence</h2>
          <p className="text-xs text-slate-600">
            Upload a field photo or paste an aquasense-file:// URI. Parts issue stock automatically.
          </p>
          <label className="block text-sm">
            <span className="text-slate-600">Inspection notes</span>
            <textarea
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              rows={2}
              value={inspectionNotes}
              onChange={(e) => setInspectionNotes(e.target.value)}
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Installation / replacement details</span>
            <textarea
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              rows={2}
              value={installationDetails}
              onChange={(e) => setInstallationDetails(e.target.value)}
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Photo storage URI (optional)</span>
            <input
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5 font-mono text-xs"
              value={photoUri}
              onChange={(e) => setPhotoUri(e.target.value)}
              placeholder="aquasense-file://..."
            />
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Upload photo (JPEG/PNG/WebP)</span>
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp"
              className="mt-1 block w-full text-sm"
              onChange={(event) => {
                const file = event.target.files?.[0];
                if (!file || !tenantId) {
                  return;
                }
                setSubmitting(true);
                void uploadTenantFile(tenantId, file)
                  .then((uploaded) => setPhotoUri(uploaded.storageUri))
                  .catch((uploadError) =>
                    setError(uploadError instanceof Error ? uploadError.message : "Upload failed"),
                  )
                  .finally(() => setSubmitting(false));
              }}
            />
          </label>
          {inventoryItems.length > 0 && stockLocations.length > 0 ? (
            <div className="grid gap-2 sm:grid-cols-3">
              <label className="block text-sm sm:col-span-2">
                <span className="text-slate-600">Part (optional)</span>
                <select
                  className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                  value={partItemId}
                  onChange={(e) => setPartItemId(e.target.value)}
                >
                  <option value="">None</option>
                  {inventoryItems.map((item) => (
                    <option key={item.id} value={item.id}>
                      {item.itemCode}
                    </option>
                  ))}
                </select>
              </label>
              <label className="block text-sm">
                <span className="text-slate-600">Qty</span>
                <input
                  className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                  value={partQuantity}
                  onChange={(e) => setPartQuantity(e.target.value)}
                />
              </label>
              <label className="block text-sm sm:col-span-3">
                <span className="text-slate-600">From location</span>
                <select
                  className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                  value={partLocationId}
                  onChange={(e) => setPartLocationId(e.target.value)}
                >
                  <option value="">Select…</option>
                  {stockLocations.map((loc) => (
                    <option key={loc.id} value={loc.id}>
                      {loc.code}
                    </option>
                  ))}
                </select>
              </label>
            </div>
          ) : null}
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-violet-700 px-3 py-1.5 text-sm text-white hover:bg-violet-800 disabled:opacity-50"
          >
            {submitting ? "Saving…" : "Save evidence"}
          </button>
        </form>
      ) : null}

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Status history</h2>
        <ul className="space-y-2 text-sm">
          {history.length === 0 ? (
            <li className="text-slate-500">No history entries.</li>
          ) : (
            history.map((entry) => (
              <li key={entry.id} className="rounded border border-slate-100 px-3 py-2">
                <span className="font-medium">
                  {entry.fromStatus ?? "—"} → {entry.toStatus}
                </span>
                <span className="ml-2 text-slate-500">
                  {new Date(entry.changedAt).toLocaleString()}
                </span>
                {entry.notes ? <p className="mt-1 text-slate-600">{entry.notes}</p> : null}
              </li>
            ))
          )}
        </ul>
      </section>

      {canManage && tenantId && workOrder?.organizationUnitId ? (
        <form
          className="max-w-md space-y-3 rounded-lg border p-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (!selectedTechnician) {
              return;
            }
            setSubmitting(true);
            void assignWorkOrderTechnician(
              tenantId,
              workOrderId,
              selectedTechnician,
              assignNotes,
            )
              .then((updated) => {
                setWorkOrder(updated);
                return listWorkOrderStatusHistory(tenantId, workOrderId);
              })
              .then(setHistory)
              .catch((submitError) =>
                setError(
                  submitError instanceof Error ? submitError.message : "Failed to assign technician",
                ),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">Assign technician</h2>
          <label className="block text-sm">
            <span className="text-slate-600">Technician</span>
            <select
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              value={selectedTechnician}
              onChange={(event) => setSelectedTechnician(event.target.value)}
            >
              <option value="">Select…</option>
              {technicians.map((tech) => (
                <option key={tech.userId} value={tech.userId}>
                  {tech.fullName ?? tech.email ?? tech.userId} ({tech.openWorkOrderCount} open)
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Notes (optional)</span>
            <textarea
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              rows={2}
              value={assignNotes}
              onChange={(event) => setAssignNotes(event.target.value)}
            />
          </label>
          <button
            type="submit"
            disabled={submitting || !selectedTechnician}
            className="rounded bg-emerald-700 px-3 py-1.5 text-sm text-white hover:bg-emerald-800 disabled:opacity-50"
          >
            {submitting ? "Assigning…" : "Assign"}
          </button>
        </form>
      ) : null}

      {canManage && tenantId ? (
        <form onSubmit={onSubmitStatus} className="max-w-md space-y-3 rounded-lg border p-4">
          <h2 className="text-lg font-medium text-slate-800">Update status</h2>
          <label className="block text-sm">
            <span className="text-slate-600">Status</span>
            <select
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              value={newStatus}
              onChange={(event) => setNewStatus(event.target.value)}
            >
              {WORK_ORDER_STATUSES.map((status) => (
                <option key={status} value={status}>
                  {status}
                </option>
              ))}
            </select>
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Notes (optional)</span>
            <textarea
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              rows={2}
              value={statusNotes}
              onChange={(event) => setStatusNotes(event.target.value)}
            />
          </label>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800 disabled:opacity-50"
          >
            {submitting ? "Saving…" : "Save status"}
          </button>
        </form>
      ) : null}
    </div>
  );
}