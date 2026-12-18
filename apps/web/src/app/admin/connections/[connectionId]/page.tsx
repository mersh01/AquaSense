"use client";

import { AuditTimeline, StatisticsCard, StatusBadge } from "@/components/shared";
import {
  fetchConnectionStatusHistory,
  getConnection,
  updateConnectionServiceLocation,
  type ConnectionStatusHistory,
  type ServiceConnection,
} from "@/lib/api/connections";
import { listConnectionInstallations, type DeviceInstallation } from "@/lib/api/devices";
import { syncServiceConnectionToMap } from "@/lib/api/gis";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getConsumptionTotals } from "@/lib/api/telemetry";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function ConnectionDetailPage() {
  const params = useParams();
  const connectionId = typeof params.connectionId === "string" ? params.connectionId : "";
  const tenantId = useActiveTenantId();

  const [connection, setConnection] = useState<ServiceConnection | null>(null);
  const [installations, setInstallations] = useState<DeviceInstallation[]>([]);
  const [history, setHistory] = useState<ConnectionStatusHistory[]>([]);
  const [canUpdate, setCanUpdate] = useState(false);
  const [canSyncMap, setCanSyncMap] = useState(false);
  const [serviceLat, setServiceLat] = useState("");
  const [serviceLon, setServiceLon] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [billableConsumption, setBillableConsumption] = useState<string | null>(null);

  useEffect(() => {
    if (!tenantId || !connectionId) {
      return;
    }
    void Promise.all([
      getConnection(tenantId, connectionId).catch(() => null),
      listConnectionInstallations(tenantId, connectionId),
      fetchConnectionStatusHistory(tenantId, connectionId),
      fetchCurrentUserPermissions(tenantId).catch(() => null),
    ])
      .then(async ([conn, inst, hist, permissions]) => {
        setConnection(conn);
        if (conn) {
          setServiceLat(conn.serviceLatitude != null ? String(conn.serviceLatitude) : "");
          setServiceLon(conn.serviceLongitude != null ? String(conn.serviceLongitude) : "");
        }
        const codes = permissions?.permissionCodes ?? [];
        setCanUpdate(
          permissions === null || hasPermission(codes, Permission.connectionUpdate),
        );
        setCanSyncMap(
          permissions === null || hasPermission(codes, Permission.gisAssetManage),
        );
        setInstallations(inst);
        setHistory(hist);

        const hasActive = inst.some((row) => row.installationStatus === "ACTIVE");
        if (hasActive) {
          const to = new Date();
          const from = new Date(to);
          from.setUTCDate(from.getUTCDate() - 90);
          try {
            const totals = await getConsumptionTotals(
              tenantId,
              { serviceConnectionId: connectionId },
              from.toISOString(),
              to.toISOString(),
            );
            const unit = totals.unit ?? "m3";
            setBillableConsumption(`${totals.billableConsumption} ${unit}`);
          } catch {
            setBillableConsumption(null);
          }
        }
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [tenantId, connectionId]);

  return (
    <div className="space-y-6">
      <Link href="/admin/connections" className="text-sm text-sky-700 hover:underline">
        ← Connections
      </Link>
      <div className="flex flex-wrap items-center gap-3">
        <h1 className="text-2xl font-semibold text-slate-900">
          {connection ? `Connection ${connection.connectionNumber}` : "Service connection"}
        </h1>
        {connection ? <StatusBadge status={connection.status} /> : null}
      </div>
      <p className="font-mono text-xs text-slate-500">{connectionId}</p>
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}

      {connection || billableConsumption ? (
        <div className="grid gap-4 sm:grid-cols-3">
          {connection ? (
            <StatisticsCard label="Service Type" value={connection.serviceType} />
          ) : null}
          {billableConsumption ? (
            <StatisticsCard
              label="Billable Consumption (90d)"
              value={billableConsumption}
              tone="sky"
            />
          ) : null}
          <StatisticsCard label="Linked Installations" value={installations.length} />
        </div>
      ) : null}

      {canUpdate && tenantId && connection ? (
        <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">Service location (map sync)</h2>
          <p className="mt-1 text-xs text-slate-500">
            Connection site coordinates; saving auto-syncs the map when you have gis.asset.manage, or
            use Sync to map manually.
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <label className="text-xs font-medium text-slate-700">
              Latitude
              <input
                type="text"
                value={serviceLat}
                onChange={(e) => setServiceLat(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
              />
            </label>
            <label className="text-xs font-medium text-slate-700">
              Longitude
              <input
                type="text"
                value={serviceLon}
                onChange={(e) => setServiceLon(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2.5 py-1.5 text-sm"
              />
            </label>
            <button
              type="button"
              className="rounded-md bg-slate-800 px-3 py-1.5 text-sm font-medium text-white hover:bg-slate-900"
              onClick={() => {
                const lat = Number.parseFloat(serviceLat);
                const lon = Number.parseFloat(serviceLon);
                if (Number.isNaN(lat) || Number.isNaN(lon)) {
                  setError("Service latitude and longitude must be valid numbers");
                  return;
                }
                void updateConnectionServiceLocation(tenantId, connectionId, {
                  latitude: lat,
                  longitude: lon,
                  locationSource: "FIELD_SURVEY",
                })
                  .then((updated) => {
                    setConnection(updated);
                    setError(null);
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Service location save failed"),
                  );
              }}
            >
              Save location
            </button>
            {canSyncMap ? (
              <button
                type="button"
                className="rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800"
                onClick={() => {
                  void syncServiceConnectionToMap(tenantId, connectionId).catch((err) =>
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

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <h2 className="text-base font-semibold text-slate-900">Meter installation history</h2>
        {installations.length > 0 ? (
          <ul className="mt-2 space-y-1.5 text-sm text-slate-700">
            {installations.map((row) => (
              <li key={row.id} className="flex items-center gap-2">
                <Link href={`/admin/devices/${row.deviceId}`} className="text-sky-800 hover:underline">
                  Device {row.deviceId}
                </Link>
                <StatusBadge status={row.installationStatus} />
                {row.notes ? <span className="text-xs text-slate-500">({row.notes})</span> : null}
              </li>
            ))}
          </ul>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No device installations linked.</p>
        ) : null}
      </section>

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <h2 className="mb-3 text-base font-semibold text-slate-900">Status history</h2>
        <AuditTimeline
          events={history.map((entry) => ({
            id: entry.id,
            timestamp: entry.changedAt ?? "",
            title: `${entry.fromStatus ?? "INIT"} → ${entry.toStatus}`,
            status: entry.toStatus,
            detail: entry.notes,
          }))}
        />
      </section>
    </div>
  );
}
