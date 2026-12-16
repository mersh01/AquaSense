"use client";

import {
  getConnection,
  updateConnectionServiceLocation,
  type ServiceConnection,
} from "@/lib/api/connections";
import { syncServiceConnectionToMap } from "@/lib/api/gis";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useCallback, useEffect, useState } from "react";

export default function ConnectionDetailPage() {
  const params = useParams<{ id: string }>();
  const connectionId = params.id;

  const [tenantId, setTenantId] = useState<string | null>(null);
  const [connection, setConnection] = useState<ServiceConnection | null>(null);
  const [canUpdate, setCanUpdate] = useState(false);
  const [canSyncMap, setCanSyncMap] = useState(false);
  const [serviceLat, setServiceLat] = useState("");
  const [serviceLon, setServiceLon] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(
    async (activeTenantId: string) => {
      setLoading(true);
      setError(null);
      try {
        const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
        const codes = permissions?.permissionCodes ?? [];
        setCanUpdate(
          permissions === null || hasPermission(codes, Permission.connectionUpdate),
        );
        setCanSyncMap(
          permissions === null || hasPermission(codes, Permission.gisAssetManage),
        );
        const conn = await getConnection(activeTenantId, connectionId);
        setConnection(conn);
        setServiceLat(conn.serviceLatitude != null ? String(conn.serviceLatitude) : "");
        setServiceLon(conn.serviceLongitude != null ? String(conn.serviceLongitude) : "");
      } catch (loadError) {
        setError(loadError instanceof Error ? loadError.message : "Failed to load connection");
      } finally {
        setLoading(false);
      }
    },
    [connectionId],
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

  return (
    <div className="space-y-6">
      <Link href="/admin/connections" className="text-sm text-sky-700 hover:underline">
        ← Service connections
      </Link>
      <h1 className="text-2xl font-semibold text-slate-900">Service connection</h1>
      {!tenantId ? (
        <p className="text-sm text-amber-700">Select a tenant in the header.</p>
      ) : null}
      {error ? <p className="text-sm text-red-600">{error}</p> : null}
      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      {connection ? (
        <dl className="grid gap-2 text-sm sm:grid-cols-2">
          <div>
            <dt className="text-slate-500">Number</dt>
            <dd className="font-medium text-slate-900">{connection.connectionNumber}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Status</dt>
            <dd className="font-medium text-slate-900">{connection.status}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Service type</dt>
            <dd>{connection.serviceType}</dd>
          </div>
          <div>
            <dt className="text-slate-500">Customer</dt>
            <dd className="font-mono text-xs">{connection.customerId}</dd>
          </div>
        </dl>
      ) : null}

      {canUpdate && tenantId && connection ? (
        <section className="rounded-md border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Service location (map sync)</h2>
          <p className="mt-1 text-sm text-slate-500">
            Connection site coordinates; saving auto-syncs the map when you have gis.asset.manage, or use Sync to
            map manually.
          </p>
          <div className="mt-3 flex flex-wrap items-end gap-3">
            <label className="text-sm text-slate-600">
              Latitude
              <input
                type="text"
                value={serviceLat}
                onChange={(e) => setServiceLat(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <label className="text-sm text-slate-600">
              Longitude
              <input
                type="text"
                value={serviceLon}
                onChange={(e) => setServiceLon(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <button
              type="button"
              className="rounded-md bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-900"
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
                className="rounded-md bg-sky-700 px-3 py-1.5 text-sm text-white hover:bg-sky-800"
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
    </div>
  );
}