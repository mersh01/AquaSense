"use client";

import {
  acknowledgeAlert,
  escalateAlert,
  getAlertHistory,
  listAlerts,
  raiseAlert,
  resolveAlert,
  type AlertHistoryEntry,
  type OperationalAlert,
} from "@/lib/api/alerts";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function AlertsAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [visible, setVisible] = useState(true);
  const [canCreate, setCanCreate] = useState(false);
  const [canManage, setCanManage] = useState(false);
  const [alerts, setAlerts] = useState<OperationalAlert[]>([]);
  const [statusFilter, setStatusFilter] = useState("");
  const [severityFilter, setSeverityFilter] = useState("");
  const [selectedHistory, setSelectedHistory] = useState<{
    alert: OperationalAlert;
    entries: AlertHistoryEntry[];
  } | null>(null);

  const [alertType, setAlertType] = useState("POTENTIAL_LEAK");
  const [severity, setSeverity] = useState("HIGH");
  const [dedupeKey, setDedupeKey] = useState("");
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(
    async (activeTenantId: string) => {
      setLoading(true);
      setError(null);
      try {
        const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
        const canRead =
          permissions === null || hasPermission(permissions.permissionCodes, Permission.alertRead);
        setVisible(canRead);
        setCanCreate(
          permissions === null || hasPermission(permissions.permissionCodes, Permission.alertCreate),
        );
        setCanManage(
          permissions === null || hasPermission(permissions.permissionCodes, Permission.alertManage),
        );
        if (!canRead) return;
        const page = await listAlerts(activeTenantId, statusFilter, severityFilter);
        setAlerts(page.content);
      } catch (e) {
        setError(e instanceof Error ? e.message : "Failed to load alerts");
      } finally {
        setLoading(false);
      }
    },
    [statusFilter, severityFilter],
  );

  useEffect(() => {
    const sync = () => {
      const current = getDevTenantId();
      setTenantId(current);
      if (current) {
        void load(current);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load]);

  async function handleRaise(e: React.FormEvent) {
    e.preventDefault();
    if (!tenantId || !title.trim()) return;
    setError(null);
    try {
      await raiseAlert(tenantId, {
        alertType,
        severity,
        dedupeKey: dedupeKey.trim() || undefined,
        title: title.trim(),
        description: description.trim() || undefined,
      });
      setTitle("");
      setDescription("");
      setDedupeKey("");
      await load(tenantId);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to raise alert");
    }
  }

  async function handleAction(
    alertId: string,
    action: "acknowledge" | "escalate" | "resolve",
  ) {
    if (!tenantId) return;
    setError(null);
    try {
      if (action === "acknowledge") {
        await acknowledgeAlert(tenantId, alertId, "Acknowledged from console");
      } else if (action === "escalate") {
        await escalateAlert(tenantId, alertId, "Escalated from console");
      } else {
        await resolveAlert(tenantId, alertId, "Resolved from console");
      }
      await load(tenantId);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Action failed");
    }
  }

  async function handleViewHistory(alert: OperationalAlert) {
    if (!tenantId) return;
    try {
      const entries = await getAlertHistory(tenantId, alert.id);
      setSelectedHistory({ alert, entries });
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to load history");
    }
  }

  if (!visible) {
    return <p className="text-sm text-slate-600">You do not have permission to view alerts.</p>;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold text-slate-900">Operational Alerts</h1>
        <p className="text-sm text-slate-600">
          Monitor, deduplicate, acknowledge, escalate, and resolve telemetry and operational exceptions.
        </p>
      </div>

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
          {error}
        </div>
      )}

      {canCreate && tenantId && (
        <form
          onSubmit={(e) => void handleRaise(e)}
          className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3"
        >
          <h2 className="text-base font-medium text-slate-900">Raise Alert</h2>
          <div className="grid gap-3 sm:grid-cols-4">
            <select
              value={alertType}
              onChange={(e) => setAlertType(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            >
              <option value="POTENTIAL_LEAK">POTENTIAL_LEAK</option>
              <option value="HIGH_CONSUMPTION">HIGH_CONSUMPTION</option>
              <option value="DEVICE_OFFLINE">DEVICE_OFFLINE</option>
              <option value="INGESTION_FAILURE">INGESTION_FAILURE</option>
              <option value="LOW_STOCK">LOW_STOCK</option>
              <option value="OPERATIONAL">OPERATIONAL</option>
            </select>
            <select
              value={severity}
              onChange={(e) => setSeverity(e.target.value)}
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            >
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="CRITICAL">CRITICAL</option>
            </select>
            <input
              type="text"
              value={dedupeKey}
              onChange={(e) => setDedupeKey(e.target.value)}
              placeholder="Dedupe key (optional)"
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            />
            <input
              type="text"
              required
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="Alert title"
              className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            />
          </div>
          <div className="flex gap-3">
            <input
              type="text"
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Description (optional)"
              className="flex-1 rounded-md border border-slate-300 px-3 py-1.5 text-sm"
            />
            <button
              type="submit"
              className="rounded-md bg-sky-700 px-4 py-1.5 text-sm font-medium text-white hover:bg-sky-800"
            >
              Raise Alert
            </button>
          </div>
        </form>
      )}

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <h2 className="text-base font-medium text-slate-900">Alerts</h2>
          <div className="flex gap-2">
            <select
              value={statusFilter}
              onChange={(e) => setStatusFilter(e.target.value)}
              className="rounded-md border border-slate-300 px-2.5 py-1 text-sm"
            >
              <option value="">All statuses</option>
              <option value="OPEN">OPEN</option>
              <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
              <option value="ESCALATED">ESCALATED</option>
              <option value="RESOLVED">RESOLVED</option>
            </select>
            <select
              value={severityFilter}
              onChange={(e) => setSeverityFilter(e.target.value)}
              className="rounded-md border border-slate-300 px-2.5 py-1 text-sm"
            >
              <option value="">All severities</option>
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="CRITICAL">CRITICAL</option>
            </select>
          </div>
        </div>

        {loading ? (
          <p className="text-sm text-slate-500">Loading alerts...</p>
        ) : alerts.length === 0 ? (
          <p className="text-sm text-slate-500">No alerts match the current filter.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead>
                <tr className="text-left text-slate-500">
                  <th className="py-2 pr-4">Title</th>
                  <th className="py-2 pr-4">Type</th>
                  <th className="py-2 pr-4">Severity</th>
                  <th className="py-2 pr-4">Status</th>
                  <th className="py-2 pr-4">Count</th>
                  <th className="py-2">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {alerts.map((a) => (
                  <tr key={a.id}>
                    <td className="py-2 pr-4 font-medium text-slate-900">{a.title}</td>
                    <td className="py-2 pr-4">{a.alertType}</td>
                    <td className="py-2 pr-4">{a.severity}</td>
                    <td className="py-2 pr-4">{a.status}</td>
                    <td className="py-2 pr-4">{a.occurrenceCount}</td>
                    <td className="py-2 flex flex-wrap gap-2">
                      {canManage && a.status === "OPEN" && (
                        <button
                          type="button"
                          onClick={() => void handleAction(a.id, "acknowledge")}
                          className="text-sky-700 hover:underline"
                        >
                          Acknowledge
                        </button>
                      )}
                      {canManage && a.status !== "RESOLVED" && (
                        <>
                          <button
                            type="button"
                            onClick={() => void handleAction(a.id, "escalate")}
                            className="text-amber-700 hover:underline"
                          >
                            Escalate
                          </button>
                          <button
                            type="button"
                            onClick={() => void handleAction(a.id, "resolve")}
                            className="text-emerald-700 hover:underline"
                          >
                            Resolve
                          </button>
                        </>
                      )}
                      <button
                        type="button"
                        onClick={() => void handleViewHistory(a)}
                        className="text-slate-600 hover:underline"
                      >
                        History
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>

      {selectedHistory && (
        <section className="rounded-lg border border-slate-200 bg-slate-50 p-4 space-y-2">
          <div className="flex items-center justify-between">
            <h3 className="text-sm font-semibold text-slate-900">
              History: {selectedHistory.alert.title}
            </h3>
            <button
              type="button"
              onClick={() => setSelectedHistory(null)}
              className="text-xs text-slate-600 hover:underline"
            >
              Close
            </button>
          </div>
          <ul className="space-y-1 text-xs text-slate-700">
            {selectedHistory.entries.map((entry) => (
              <li key={entry.id}>
                <strong>{entry.action}</strong> ({entry.fromStatus ?? "—"} → {entry.toStatus ?? "—"})
                {entry.notes ? `: ${entry.notes}` : ""}
              </li>
            ))}
          </ul>
        </section>
      )}
    </div>
  );
}
