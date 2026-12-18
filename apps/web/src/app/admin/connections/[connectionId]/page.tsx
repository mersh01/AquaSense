"use client";

import { AuditTimeline, StatisticsCard, StatusBadge } from "@/components/shared";
import {
  assignConnectionServiceArea,
  fetchConnectionStatusHistory,
  getConnection,
  listOrganizationAssignmentHistory,
  listServiceAreaAssignmentHistory,
  transferConnectionOrganization,
  updateConnectionServiceLocation,
  type ConnectionStatusHistory,
  type OrganizationAssignmentPeriod,
  type ServiceAreaAssignmentPeriod,
  type ServiceConnection,
} from "@/lib/api/connections";
import { listServiceBoundaries } from "@/lib/api/gis";
import { listOrganizationUnits, type OrganizationUnit } from "@/lib/api/organization";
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
  const [orgUnits, setOrgUnits] = useState<OrganizationUnit[]>([]);
  const [boundaryOptions, setBoundaryOptions] = useState<{ id: string; name: string }[]>([]);
  const [orgHistory, setOrgHistory] = useState<OrganizationAssignmentPeriod[]>([]);
  const [areaHistory, setAreaHistory] = useState<ServiceAreaAssignmentPeriod[]>([]);
  const [targetOrgUnitId, setTargetOrgUnitId] = useState("");
  const [orgEffectiveFrom, setOrgEffectiveFrom] = useState("2027-01-01");
  const [orgTransferReason, setOrgTransferReason] = useState("");
  const [targetBoundaryId, setTargetBoundaryId] = useState("");
  const [areaEffectiveFrom, setAreaEffectiveFrom] = useState("2027-02-01");
  const [areaReason, setAreaReason] = useState("");

  const reloadAssignments = async (activeTenantId: string, activeConnectionId: string) => {
    const [orgHist, areaHist] = await Promise.all([
      listOrganizationAssignmentHistory(activeTenantId, activeConnectionId),
      listServiceAreaAssignmentHistory(activeTenantId, activeConnectionId),
    ]);
    setOrgHistory(orgHist);
    setAreaHistory(areaHist);
  };

  useEffect(() => {
    if (!tenantId || !connectionId) {
      return;
    }
    void Promise.all([
      getConnection(tenantId, connectionId).catch(() => null),
      listConnectionInstallations(tenantId, connectionId),
      fetchConnectionStatusHistory(tenantId, connectionId),
      fetchCurrentUserPermissions(tenantId).catch(() => null),
      listOrganizationUnits(tenantId).catch(() => []),
    ])
      .then(async ([conn, inst, hist, permissions, units]) => {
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
        setOrgUnits(units);
        if (units.length > 0) {
          setTargetOrgUnitId((current) => current || units[0]?.id || "");
        }
        await reloadAssignments(tenantId, connectionId);
        if (conn) {
          const boundaries = await listServiceBoundaries(tenantId, {
            organizationUnitId: conn.organizationUnitId,
            size: 100,
          }).catch(() => ({ content: [] }));
          const opts = boundaries.content.map((b) => ({ id: b.id, name: b.name }));
          setBoundaryOptions(opts);
          if (opts.length > 0) {
            setTargetBoundaryId((current) => current || opts[0]?.id || "");
          }
        }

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

      {connection ? (
        <p className="text-sm text-slate-600">
          Organization unit:{" "}
          <span className="font-mono text-xs">{connection.organizationUnitId}</span>
          {connection.serviceBoundaryId ? (
            <>
              {" "}
              · Service area:{" "}
              <span className="font-mono text-xs">{connection.serviceBoundaryId}</span>
            </>
          ) : null}
        </p>
      ) : null}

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

      {canUpdate && tenantId && connection ? (
        <section className="space-y-4 rounded-lg border border-slate-200 bg-white p-4 shadow-sm text-sm">
          <h2 className="text-base font-semibold text-slate-900">Organization &amp; service area</h2>
          <div className="flex flex-wrap items-end gap-2">
            <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
              Transfer to org unit
              <select
                className="rounded-md border border-slate-300 px-2 py-1.5"
                value={targetOrgUnitId}
                onChange={(e) => setTargetOrgUnitId(e.target.value)}
              >
                {orgUnits.map((u) => (
                  <option key={u.id} value={u.id}>
                    {u.code} — {u.name}
                  </option>
                ))}
              </select>
            </label>
            <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
              Effective from
              <input
                type="date"
                className="rounded-md border border-slate-300 px-2 py-1.5"
                value={orgEffectiveFrom}
                onChange={(e) => setOrgEffectiveFrom(e.target.value)}
              />
            </label>
            <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
              Reason
              <input
                className="rounded-md border border-slate-300 px-2 py-1.5"
                value={orgTransferReason}
                onChange={(e) => setOrgTransferReason(e.target.value)}
              />
            </label>
            <button
              type="button"
              className="rounded-md bg-slate-800 px-3 py-1.5 text-sm font-medium text-white"
              onClick={() => {
                void transferConnectionOrganization(tenantId, connectionId, {
                  targetOrganizationUnitId: targetOrgUnitId,
                  effectiveFrom: `${orgEffectiveFrom}T00:00:00Z`,
                  reason: orgTransferReason,
                })
                  .then(async (updated) => {
                    setConnection(updated);
                    await reloadAssignments(tenantId, connectionId);
                    setError(null);
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Organization transfer failed"),
                  );
              }}
            >
              Transfer org unit
            </button>
          </div>
          {boundaryOptions.length > 0 ? (
            <div className="flex flex-wrap items-end gap-2 border-t border-slate-100 pt-3">
              <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
                Service boundary
                <select
                  className="rounded-md border border-slate-300 px-2 py-1.5"
                  value={targetBoundaryId}
                  onChange={(e) => setTargetBoundaryId(e.target.value)}
                >
                  {boundaryOptions.map((b) => (
                    <option key={b.id} value={b.id}>
                      {b.name}
                    </option>
                  ))}
                </select>
              </label>
              <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
                Effective from
                <input
                  type="date"
                  className="rounded-md border border-slate-300 px-2 py-1.5"
                  value={areaEffectiveFrom}
                  onChange={(e) => setAreaEffectiveFrom(e.target.value)}
                />
              </label>
              <label className="flex flex-col gap-1 text-xs font-medium text-slate-700">
                Reason
                <input
                  className="rounded-md border border-slate-300 px-2 py-1.5"
                  value={areaReason}
                  onChange={(e) => setAreaReason(e.target.value)}
                />
              </label>
              <button
                type="button"
                className="rounded-md bg-sky-700 px-3 py-1.5 text-sm font-medium text-white"
                onClick={() => {
                  void assignConnectionServiceArea(tenantId, connectionId, {
                    serviceBoundaryId: targetBoundaryId || null,
                    effectiveFrom: `${areaEffectiveFrom}T00:00:00Z`,
                    reason: areaReason,
                  })
                    .then(async (updated) => {
                      setConnection(updated);
                      await reloadAssignments(tenantId, connectionId);
                      setError(null);
                    })
                    .catch((err) =>
                      setError(err instanceof Error ? err.message : "Service area assignment failed"),
                    );
                }}
              >
                Assign service area
              </button>
            </div>
          ) : (
            <p className="text-xs text-slate-500">
              No service boundaries for this org unit — create one under GIS → service boundaries.
            </p>
          )}
          {orgHistory.length > 0 ? (
            <div>
              <h3 className="text-xs font-semibold uppercase text-slate-500">Org assignment history</h3>
              <ul className="mt-1 space-y-0.5 font-mono text-xs text-slate-700">
                {orgHistory.map((row) => (
                  <li key={row.id}>
                    {row.organizationUnitId} · {row.effectiveFrom} → {row.effectiveUntil ?? "open"}
                  </li>
                ))}
              </ul>
            </div>
          ) : null}
          {areaHistory.length > 0 ? (
            <div>
              <h3 className="text-xs font-semibold uppercase text-slate-500">Service area history</h3>
              <ul className="mt-1 space-y-0.5 font-mono text-xs text-slate-700">
                {areaHistory.map((row) => (
                  <li key={row.id}>
                    {row.serviceBoundaryId ?? "none"} · {row.effectiveFrom} →{" "}
                    {row.effectiveUntil ?? "open"}
                  </li>
                ))}
              </ul>
            </div>
          ) : null}
        </section>
      ) : null}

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
