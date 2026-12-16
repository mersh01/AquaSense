"use client";

import {
  getWorkOrder,
  listWorkOrderStatusHistory,
  updateWorkOrderStatus,
  type WorkOrder,
  type WorkOrderStatusHistoryEntry,
} from "@/lib/api/maintenance";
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
  const [workOrder, setWorkOrder] = useState<WorkOrder | null>(null);
  const [history, setHistory] = useState<WorkOrderStatusHistoryEntry[]>([]);
  const [newStatus, setNewStatus] = useState<string>("IN_PROGRESS");
  const [statusNotes, setStatusNotes] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);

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
        setCanManage(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderManage),
        );
        const [order, hist] = await Promise.all([
          getWorkOrder(activeTenantId, workOrderId),
          listWorkOrderStatusHistory(activeTenantId, workOrderId),
        ]);
        setWorkOrder(order);
        setHistory(hist);
        setNewStatus(order.status);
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