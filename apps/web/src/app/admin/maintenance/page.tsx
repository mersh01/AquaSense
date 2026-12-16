"use client";

import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import {
  createMaintenanceRequest,
  createPreventiveSchedule,
  createWorkOrder,
  generatePreventiveWorkOrder,
  listMaintenanceRequests,
  listPreventiveDueTasks,
  listPreventiveSchedules,
  listWorkOrders,
  updatePreventiveScheduleStatus,
  type MaintenanceRequest,
  type PreventiveSchedule,
  type WorkOrder,
} from "@/lib/api/maintenance";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function MaintenanceAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [requests, setRequests] = useState<MaintenanceRequest[]>([]);
  const [workOrders, setWorkOrders] = useState<WorkOrder[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [canCreate, setCanCreate] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [connections, setConnections] = useState<ServiceConnection[]>([]);
  const [connectionId, setConnectionId] = useState("");
  const [issueType, setIssueType] = useState("LEAK");
  const [description, setDescription] = useState("");
  const [priority, setPriority] = useState("NORMAL");
  const [canCreateWorkOrder, setCanCreateWorkOrder] = useState(false);
  const [workOrderRequestId, setWorkOrderRequestId] = useState("");
  const [workOrderNotes, setWorkOrderNotes] = useState("");
  const [canManageSchedule, setCanManageSchedule] = useState(false);
  const [canReadSchedule, setCanReadSchedule] = useState(false);
  const [dueSchedules, setDueSchedules] = useState<PreventiveSchedule[]>([]);
  const [allSchedules, setAllSchedules] = useState<PreventiveSchedule[]>([]);
  const [prevConnectionId, setPrevConnectionId] = useState("");
  const [prevTitle, setPrevTitle] = useState("");
  const [prevIntervalDays, setPrevIntervalDays] = useState("30");

  const load = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const canRead =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.maintenanceRequestRead) ||
        hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderRead);
      setVisible(canRead);
      setCanCreate(
        permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.maintenanceRequestCreate),
      );
      setCanCreateWorkOrder(
        permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.maintenanceWorkOrderManage),
      );
      const scheduleRead =
        permissions === null ||
        hasPermission(permissions.permissionCodes, Permission.maintenanceScheduleRead);
      setCanManageSchedule(
        permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.maintenanceScheduleManage),
      );
      setCanReadSchedule(scheduleRead);
      if (!canRead) {
        return;
      }
      const [requestPage, workOrderPage, connectionPage, dueReport, schedulePage] = await Promise.all([
        listMaintenanceRequests(activeTenantId),
        listWorkOrders(activeTenantId),
        listConnections(activeTenantId, 0, 50).catch(() => ({ content: [] })),
        scheduleRead
          ? listPreventiveDueTasks(activeTenantId).catch(() => ({ schedules: [] }))
          : Promise.resolve({ schedules: [] as PreventiveSchedule[] }),
        scheduleRead
          ? listPreventiveSchedules(activeTenantId).catch(() => ({ content: [] }))
          : Promise.resolve({ content: [] as PreventiveSchedule[] }),
      ]);
      setConnections(connectionPage.content);
      setRequests(requestPage.content);
      setWorkOrders(workOrderPage.content);
      setDueSchedules(dueReport.schedules);
      setAllSchedules(schedulePage.content);
    } catch (loadError) {
      setError(loadError instanceof Error ? loadError.message : "Failed to load maintenance data");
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
      <p className="text-sm text-slate-600">You do not have permission to view maintenance.</p>
    );
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Maintenance</h1>
        <p className="mt-1 text-sm text-slate-600">
          Service requests and field work orders for the selected tenant.
        </p>
      </div>
      {!tenantId ? (
        <p className="text-sm text-amber-700">Select a tenant to load maintenance records.</p>
      ) : null}
      {error ? <p className="text-sm text-red-600">{error}</p> : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      {tenantId && canCreate && !loading ? (
        <form
          className="space-y-3 rounded-lg border border-slate-200 p-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (!connectionId.trim() || !description.trim()) {
              return;
            }
            setSubmitting(true);
            void createMaintenanceRequest(tenantId, {
              serviceConnectionId: connectionId,
              issueType: issueType.trim(),
              description: description.trim(),
              priority,
            })
              .then(() => {
                setDescription("");
                return load(tenantId);
              })
              .catch((submitError) =>
                setError(
                  submitError instanceof Error ? submitError.message : "Failed to create request",
                ),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">New maintenance request</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Service connection</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={connectionId}
                onChange={(event) => setConnectionId(event.target.value)}
                required
              >
                <option value="">Select connection…</option>
                {connections.map((conn) => (
                  <option key={conn.id} value={conn.id}>
                    {conn.connectionNumber} — {conn.serviceAddress}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Issue type</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={issueType}
                onChange={(event) => setIssueType(event.target.value)}
                required
              />
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Priority</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={priority}
                onChange={(event) => setPriority(event.target.value)}
              >
                <option value="LOW">LOW</option>
                <option value="NORMAL">NORMAL</option>
                <option value="HIGH">HIGH</option>
                <option value="URGENT">URGENT</option>
              </select>
            </label>
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Description</span>
              <textarea
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                rows={3}
                value={description}
                onChange={(event) => setDescription(event.target.value)}
                required
              />
            </label>
          </div>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800 disabled:opacity-50"
          >
            {submitting ? "Creating…" : "Create request"}
          </button>
        </form>
      ) : null}

      {tenantId && canCreateWorkOrder && !loading ? (
        <form
          className="space-y-3 rounded-lg border border-emerald-200 p-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (!workOrderRequestId) {
              return;
            }
            setSubmitting(true);
            void createWorkOrder(tenantId, {
              maintenanceRequestId: workOrderRequestId,
              notes: workOrderNotes.trim() || undefined,
            })
              .then(() => {
                setWorkOrderNotes("");
                return load(tenantId);
              })
              .catch((submitError) =>
                setError(
                  submitError instanceof Error ? submitError.message : "Failed to create work order",
                ),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">Create work order</h2>
          <label className="block text-sm">
            <span className="text-slate-600">Maintenance request</span>
            <select
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              value={workOrderRequestId}
              onChange={(event) => setWorkOrderRequestId(event.target.value)}
              required
            >
              <option value="">Select open request…</option>
              {requests
                .filter((r) => r.status !== "RESOLVED" && r.status !== "CANCELLED")
                .map((r) => (
                  <option key={r.id} value={r.id}>
                    {r.issueType} — {r.status} ({r.id.slice(0, 8)}…)
                  </option>
                ))}
            </select>
          </label>
          <label className="block text-sm">
            <span className="text-slate-600">Notes (optional)</span>
            <input
              className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
              value={workOrderNotes}
              onChange={(event) => setWorkOrderNotes(event.target.value)}
            />
          </label>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-emerald-700 px-3 py-1.5 text-sm text-white hover:bg-emerald-800 disabled:opacity-50"
          >
            {submitting ? "Creating…" : "Create work order"}
          </button>
        </form>
      ) : null}

      {tenantId && !loading && canReadSchedule && dueSchedules.length > 0 ? (
        <section className="space-y-3 rounded-lg border border-violet-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Preventive tasks due</h2>
          <ul className="space-y-2 text-sm">
            {dueSchedules.map((schedule) => (
              <li
                key={schedule.id}
                className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 pb-2"
              >
                <span>
                  {schedule.title} · due {new Date(schedule.nextDueAt).toLocaleString()}
                </span>
                {canManageSchedule ? (
                  <button
                    type="button"
                    disabled={submitting}
                    className="rounded bg-violet-700 px-2 py-1 text-xs text-white hover:bg-violet-800 disabled:opacity-50"
                    onClick={() => {
                      setSubmitting(true);
                      void generatePreventiveWorkOrder(tenantId, schedule.id)
                        .then(() => load(tenantId))
                        .catch((submitError) =>
                          setError(
                            submitError instanceof Error
                              ? submitError.message
                              : "Generate work order failed",
                          ),
                        )
                        .finally(() => setSubmitting(false));
                    }}
                  >
                    Generate work order
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      {tenantId && canReadSchedule && !loading && allSchedules.length > 0 ? (
        <section className="space-y-2">
          <h2 className="text-lg font-medium text-slate-800">Preventive schedules</h2>
          <ul className="space-y-2 text-sm">
            {allSchedules.map((schedule) => (
              <li
                key={schedule.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded border border-slate-200 px-3 py-2"
              >
                <span>
                  {schedule.title} · {schedule.status} · due {schedule.nextDueAt}
                </span>
                {canManageSchedule && schedule.status === "ACTIVE" ? (
                  <button
                    type="button"
                    disabled={submitting || schedule.openWorkOrderId != null}
                    className="rounded bg-slate-600 px-2 py-1 text-xs text-white hover:bg-slate-700 disabled:opacity-50"
                    title={
                      schedule.openWorkOrderId
                        ? "Close open preventive work order first"
                        : "Deactivate schedule"
                    }
                    onClick={() => {
                      setSubmitting(true);
                      void updatePreventiveScheduleStatus(tenantId, schedule.id, "INACTIVE")
                        .then(() => load(tenantId))
                        .catch((submitError) =>
                          setError(
                            submitError instanceof Error
                              ? submitError.message
                              : "Deactivate failed",
                          ),
                        )
                        .finally(() => setSubmitting(false));
                    }}
                  >
                    Deactivate
                  </button>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
      ) : null}

      {tenantId && canManageSchedule && !loading ? (
        <form
          className="space-y-3 rounded-lg border border-violet-200 p-4"
          onSubmit={(event) => {
            event.preventDefault();
            if (!prevConnectionId.trim() || !prevTitle.trim()) {
              return;
            }
            const interval = Number.parseInt(prevIntervalDays, 10);
            if (!Number.isFinite(interval) || interval <= 0) {
              return;
            }
            setSubmitting(true);
            const firstDueAt = new Date().toISOString();
            void createPreventiveSchedule(tenantId, {
              serviceConnectionId: prevConnectionId,
              title: prevTitle.trim(),
              intervalDays: interval,
              firstDueAt,
            })
              .then(() => {
                setPrevTitle("");
                return load(tenantId);
              })
              .catch((submitError) =>
                setError(
                  submitError instanceof Error ? submitError.message : "Failed to create schedule",
                ),
              )
              .finally(() => setSubmitting(false));
          }}
        >
          <h2 className="text-lg font-medium text-slate-800">New preventive schedule</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            <label className="block text-sm sm:col-span-2">
              <span className="text-slate-600">Service connection</span>
              <select
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={prevConnectionId}
                onChange={(event) => setPrevConnectionId(event.target.value)}
                required
              >
                <option value="">Select connection…</option>
                {connections.map((conn) => (
                  <option key={conn.id} value={conn.id}>
                    {conn.connectionNumber}
                  </option>
                ))}
              </select>
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Title</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={prevTitle}
                onChange={(event) => setPrevTitle(event.target.value)}
                required
              />
            </label>
            <label className="block text-sm">
              <span className="text-slate-600">Interval (days)</span>
              <input
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5"
                value={prevIntervalDays}
                onChange={(event) => setPrevIntervalDays(event.target.value)}
                required
              />
            </label>
          </div>
          <p className="text-xs text-slate-500">
            First due date is set to now so the schedule appears in the due-tasks list immediately.
          </p>
          <button
            type="submit"
            disabled={submitting}
            className="rounded bg-violet-700 px-3 py-1.5 text-sm text-white hover:bg-violet-800 disabled:opacity-50"
          >
            {submitting ? "Saving…" : "Create schedule"}
          </button>
        </form>
      ) : null}

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Requests</h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className="px-3 py-2 font-medium">Issue</th>
                <th className="px-3 py-2 font-medium">Priority</th>
                <th className="px-3 py-2 font-medium">Status</th>
                <th className="px-3 py-2 font-medium">Connection</th>
                <th className="px-3 py-2 font-medium">Created</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {requests.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    No maintenance requests.
                  </td>
                </tr>
              ) : (
                requests.map((row) => (
                  <tr key={row.id}>
                    <td className="px-3 py-2">
                      <span className="font-medium text-slate-900">{row.issueType}</span>
                      <p className="max-w-md truncate text-xs text-slate-500">{row.description}</p>
                    </td>
                    <td className="px-3 py-2">{row.priority}</td>
                    <td className="px-3 py-2">{row.status}</td>
                    <td className="px-3 py-2 font-mono text-xs">
                      {row.serviceConnectionId ?? row.deviceId ?? "—"}
                    </td>
                    <td className="px-3 py-2 whitespace-nowrap">
                      {new Date(row.createdAt).toLocaleString()}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Work orders</h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200">
          <table className="min-w-full text-left text-sm">
            <thead className="bg-slate-50 text-slate-600">
              <tr>
                <th className="px-3 py-2 font-medium">ID</th>
                <th className="px-3 py-2 font-medium">Status</th>
                <th className="px-3 py-2 font-medium">Assigned</th>
                <th className="px-3 py-2 font-medium">Scheduled</th>
                <th className="px-3 py-2 font-medium">Details</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {workOrders.length === 0 ? (
                <tr>
                  <td colSpan={5} className="px-3 py-4 text-slate-500">
                    No work orders.
                  </td>
                </tr>
              ) : (
                workOrders.map((row) => (
                  <tr key={row.id}>
                    <td className="px-3 py-2 font-mono text-xs">{row.id.slice(0, 8)}…</td>
                    <td className="px-3 py-2">{row.status}</td>
                    <td className="px-3 py-2 font-mono text-xs">{row.assignedTo ?? "—"}</td>
                    <td className="px-3 py-2 whitespace-nowrap">
                      {row.scheduledAt ? new Date(row.scheduledAt).toLocaleString() : "—"}
                    </td>
                    <td className="px-3 py-2">
                      <Link
                        href={`/admin/maintenance/work-orders/${row.id}`}
                        className="text-sky-700 hover:underline"
                      >
                        View
                      </Link>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  );
}