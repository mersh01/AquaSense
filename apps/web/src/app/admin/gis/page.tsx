"use client";

import { MapViewer } from "@/components/gis/MapViewer";
import {
  createGeographicAsset,
  getMapFeatures,
  listGeographicAssets,
  listServiceBoundaries,
  type GeographicAsset,
  type MapFeatures,
  type ServiceBoundary,
} from "@/lib/api/gis";
import { listOrganizationUnits, type OrganizationUnit } from "@/lib/api/organization";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function GisAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [canRead, setCanRead] = useState(true);
  const [canManage, setCanManage] = useState(false);
  const [units, setUnits] = useState<OrganizationUnit[]>([]);
  const [selectedUnitId, setSelectedUnitId] = useState("");
  const [assets, setAssets] = useState<GeographicAsset[]>([]);
  const [boundaries, setBoundaries] = useState<ServiceBoundary[]>([]);
  const [assetType, setAssetType] = useState("METER");
  const [assetName, setAssetName] = useState("");
  const [latitude, setLatitude] = useState("");
  const [longitude, setLongitude] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [mapFeatures, setMapFeatures] = useState<MapFeatures | null>(null);
  const [clusterMap, setClusterMap] = useState(true);

  const load = useCallback(async (activeTenantId: string, unitId: string) => {
    setLoading(true);
    setError(null);
    try {
      const permissions = await fetchCurrentUserPermissions(activeTenantId).catch(() => null);
      const read =
        permissions === null || hasPermission(permissions.permissionCodes, Permission.gisAssetRead);
      const manage =
        permissions !== null && hasPermission(permissions.permissionCodes, Permission.gisAssetManage);
      setCanRead(read);
      setCanManage(manage);
      if (!read) return;

      const [orgUnits, assetPage, boundaryPage] = await Promise.all([
        listOrganizationUnits(activeTenantId).catch(() => [] as OrganizationUnit[]),
        listGeographicAssets(activeTenantId, {
          organizationUnitId: unitId || undefined,
        }),
        listServiceBoundaries(activeTenantId, {
          organizationUnitId: unitId || undefined,
        }),
      ]);
      setUnits(orgUnits);
      if (!unitId && orgUnits.length > 0) {
        setSelectedUnitId(orgUnits[0].id);
      }
      setAssets(assetPage.content);
      setBoundaries(boundaryPage.content);

      const pointAssets = assetPage.content.filter(
        (a) => a.geometryType === "POINT" && a.latitude != null && a.longitude != null,
      );
      if (pointAssets.length > 0) {
        const lats = pointAssets.map((a) => a.latitude as number);
        const lons = pointAssets.map((a) => a.longitude as number);
        const pad = 0.05;
        const map = await getMapFeatures(activeTenantId, {
          minLat: Math.min(...lats) - pad,
          maxLat: Math.max(...lats) + pad,
          minLon: Math.min(...lons) - pad,
          maxLon: Math.max(...lons) + pad,
          organizationUnitId: unitId || undefined,
          includeSubtree: true,
          cluster: clusterMap,
          clusterCellDegrees: 0.02,
        });
        setMapFeatures(map);
      } else {
        setMapFeatures(null);
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : "Failed to load GIS data");
    } finally {
      setLoading(false);
    }
  }, [clusterMap]);

  useEffect(() => {
    const sync = () => {
      const current = getDevTenantId();
      setTenantId(current);
      if (current) {
        void load(current, selectedUnitId);
      }
    };
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, [load, selectedUnitId]);

  async function handleCreatePoint(e: React.FormEvent) {
    e.preventDefault();
    if (!tenantId || !selectedUnitId || !assetName.trim()) return;
    const lat = Number.parseFloat(latitude);
    const lon = Number.parseFloat(longitude);
    if (Number.isNaN(lat) || Number.isNaN(lon)) {
      setError("Latitude and longitude must be valid numbers");
      return;
    }
    setError(null);
    try {
      await createGeographicAsset(tenantId, {
        organizationUnitId: selectedUnitId,
        assetType,
        name: assetName.trim(),
        geometryType: "POINT",
        latitude: lat,
        longitude: lon,
        locationSource: "MANUAL",
      });
      setAssetName("");
      setLatitude("");
      setLongitude("");
      await load(tenantId, selectedUnitId);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to create asset");
    }
  }

  if (!canRead) {
    return <p className="text-sm text-slate-600">You do not have permission to view GIS assets.</p>;
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold text-slate-900">Geographic Assets</h1>
          <p className="text-sm text-slate-600">
            Tenant-scoped point assets and service boundaries (GeoJSON when PostGIS is unavailable).
          </p>
        </div>
        {units.length > 0 && tenantId && (
          <select
            value={selectedUnitId}
            onChange={(e) => setSelectedUnitId(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
          >
            {units.map((u) => (
              <option key={u.id} value={u.id}>
                {u.name} ({u.code})
              </option>
            ))}
          </select>
        )}
      </div>

      {error && (
        <div className="rounded-md border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">{error}</div>
      )}
      {loading && <p className="text-sm text-slate-500">Loading…</p>}

      {mapFeatures && (
        <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-3">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-lg font-medium text-slate-900">Map preview</h2>
            <label className="flex items-center gap-2 text-sm text-slate-600">
              <input
                type="checkbox"
                checked={clusterMap}
                onChange={(e) => setClusterMap(e.target.checked)}
              />
              Cluster nearby points
            </label>
          </div>
          <MapViewer
            minLat={mapFeatures.minLat}
            maxLat={mapFeatures.maxLat}
            minLon={mapFeatures.minLon}
            maxLon={mapFeatures.maxLon}
            points={mapFeatures.points.map((p) => ({
              id: p.id,
              name: p.name,
              assetType: p.assetType,
              latitude: p.latitude,
              longitude: p.longitude,
            }))}
            clusters={mapFeatures.clusters.map((c) => ({
              latitude: c.latitude,
              longitude: c.longitude,
              pointCount: c.pointCount,
            }))}
          />
        </section>
      )}

      {canManage && selectedUnitId && (
        <form
          onSubmit={(e) => void handleCreatePoint(e)}
          className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm grid gap-3 sm:grid-cols-5"
        >
          <select
            value={assetType}
            onChange={(e) => setAssetType(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
          >
            <option value="METER">METER</option>
            <option value="CUSTOMER">CUSTOMER</option>
            <option value="INFRASTRUCTURE">INFRASTRUCTURE</option>
            <option value="OTHER">OTHER</option>
          </select>
          <input
            type="text"
            required
            placeholder="Name"
            value={assetName}
            onChange={(e) => setAssetName(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm sm:col-span-2"
          />
          <input
            type="text"
            required
            placeholder="Latitude"
            value={latitude}
            onChange={(e) => setLatitude(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
          />
          <input
            type="text"
            required
            placeholder="Longitude"
            value={longitude}
            onChange={(e) => setLongitude(e.target.value)}
            className="rounded-md border border-slate-300 px-3 py-1.5 text-sm"
          />
          <button
            type="submit"
            className="rounded-md bg-sky-700 px-4 py-1.5 text-sm font-medium text-white hover:bg-sky-800 sm:col-span-5 sm:w-fit"
          >
            Add point asset
          </button>
        </form>
      )}

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900">Point &amp; vector assets</h2>
        {assets.length === 0 ? (
          <p className="mt-2 text-sm text-slate-500">No geographic assets yet.</p>
        ) : (
          <table className="mt-3 min-w-full divide-y divide-slate-200 text-sm">
            <thead>
              <tr className="text-left text-slate-500">
                <th className="py-2 pr-4">Name</th>
                <th className="py-2 pr-4">Type</th>
                <th className="py-2 pr-4">Geometry</th>
                <th className="py-2">Coordinates</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {assets.map((a) => (
                <tr key={a.id}>
                  <td className="py-2 pr-4 font-medium text-slate-900">{a.name}</td>
                  <td className="py-2 pr-4">{a.assetType}</td>
                  <td className="py-2 pr-4">{a.geometryType}</td>
                  <td className="py-2">
                    {a.geometryType === "POINT"
                      ? `${a.latitude ?? "—"}, ${a.longitude ?? "—"}`
                      : "GeoJSON"}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>

      <section className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <h2 className="text-lg font-medium text-slate-900">Service boundaries</h2>
        {boundaries.length === 0 ? (
          <p className="mt-2 text-sm text-slate-500">No service boundaries yet.</p>
        ) : (
          <ul className="mt-2 space-y-2 text-sm">
            {boundaries.map((b) => (
              <li key={b.id} className="rounded border border-slate-100 px-3 py-2">
                <span className="font-medium text-slate-900">{b.name}</span>
                <span className="text-slate-500"> · {(b.boundaryGeojson.type as string) ?? "Polygon"}</span>
              </li>
            ))}
          </ul>
        )}
      </section>
    </div>
  );
}