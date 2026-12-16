"use client";

import {
  getDevice,
  listDeviceCredentials,
  listDeviceInstallations,
  revokeDeviceCredential,
  type Device,
  type DeviceCredential,
  type DeviceInstallation,
} from "@/lib/api/devices";
import { linkSerialUnitToDevice, listSerialUnits, type SerialUnit } from "@/lib/api/inventory";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { hasPermission, Permission } from "@/lib/permissions";
import {
  getIngestionSummary,
  listIngestionFailures,
  listMeterReadings,
  type IngestionFailure,
  type MeterReading,
  type TelemetryIngestionSummary,
} from "@/lib/api/telemetry";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function DeviceDetailPage() {
  const params = useParams();
  const deviceId = typeof params.deviceId === "string" ? params.deviceId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [installations, setInstallations] = useState<DeviceInstallation[]>([]);
  const [credentials, setCredentials] = useState<DeviceCredential[]>([]);
  const [readings, setReadings] = useState<MeterReading[]>([]);
  const [ingestionFailures, setIngestionFailures] = useState<IngestionFailure[]>([]);
  const [ingestionSummary, setIngestionSummary] = useState<TelemetryIngestionSummary | null>(null);
  const [device, setDevice] = useState<Device | null>(null);
  const [serialCandidates, setSerialCandidates] = useState<SerialUnit[]>([]);
  const [canLinkSerial, setCanLinkSerial] = useState(false);
  const [linking, setLinking] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !deviceId) {
      return;
    }
    void Promise.all([
      getDevice(id, deviceId),
      listDeviceInstallations(id, deviceId),
      listDeviceCredentials(id, deviceId),
      listMeterReadings(id, { deviceId }),
      listIngestionFailures(id, deviceId),
      getIngestionSummary(id, deviceId),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(async ([dev, inst, creds, readingPage, failurePage, summary, permissions]) => {
        setDevice(dev);
        setInstallations(inst);
        setCredentials(creds);
        setReadings(readingPage.content);
        setIngestionFailures(failurePage.content);
        setIngestionSummary(summary);
        const canManageSerial =
          permissions === null ||
          hasPermission(permissions.permissionCodes, Permission.inventorySerialManage);
        setCanLinkSerial(canManageSerial);
        if (canManageSerial) {
          const serialPage = await listSerialUnits(id, 0, 20, {
            q: dev.serialNumber,
            status: "IN_STOCK",
          });
          setSerialCandidates(
            serialPage.content.filter((unit) => unit.serialNumber === dev.serialNumber),
          );
        }
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [deviceId]);

  return (
    <div className="space-y-6">
      <Link href="/admin/devices" className="text-sm text-sky-700 hover:underline">
        ← Devices
      </Link>
      <h1 className="text-xl font-semibold text-slate-900">Device detail</h1>
      <p className="font-mono text-xs text-slate-500">{deviceId}</p>
      {device ? (
        <p className="text-sm text-slate-600">
          Serial <span className="font-mono">{device.serialNumber}</span> · {device.status}
        </p>
      ) : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}

      <section>
        <h2 className="text-lg font-medium text-slate-800">Installation history</h2>
        {installations.length > 0 ? (
          <ul className="mt-2 space-y-1 text-sm text-slate-700">
            {installations.map((row) => (
              <li key={row.id}>
                {row.installationStatus} — connection {row.serviceConnectionId}
                {row.notes ? ` (${row.notes})` : ""}
              </li>
            ))}
          </ul>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No installations recorded.</p>
        ) : null}
      </section>

      {tenantId && canLinkSerial && device ? (
        <section className="rounded-md border border-indigo-200 p-4 text-sm">
          <h2 className="text-lg font-medium text-slate-800">Inventory serial link</h2>
          <p className="mt-1 text-slate-600">
            Link an in-stock serialized unit whose serial matches this device registry serial. This
            issues stock and marks the unit installed.
          </p>
          {serialCandidates.length > 0 ? (
            <ul className="mt-3 space-y-2">
              {serialCandidates.map((unit) => (
                <li key={unit.id} className="flex flex-wrap items-center gap-2">
                  <span className="font-mono text-xs">{unit.serialNumber}</span>
                  <span className="text-slate-500">({unit.status})</span>
                  <button
                    type="button"
                    disabled={linking}
                    className="rounded bg-indigo-700 px-2 py-1 text-xs text-white hover:bg-indigo-800 disabled:opacity-50"
                    onClick={() => {
                      setLinking(true);
                      void linkSerialUnitToDevice(tenantId, unit.id, deviceId)
                        .then(() => {
                          setSerialCandidates([]);
                          setError(null);
                        })
                        .catch((linkError) =>
                          setError(
                            linkError instanceof Error ? linkError.message : "Serial link failed",
                          ),
                        )
                        .finally(() => setLinking(false));
                    }}
                  >
                    Link to device
                  </button>
                </li>
              ))}
            </ul>
          ) : (
            <p className="mt-2 text-slate-500">No matching in-stock serial units found.</p>
          )}
        </section>
      ) : null}

      {ingestionSummary ? (
        <section className="rounded-md border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
          <h2 className="text-lg font-medium text-slate-800">Ingestion health</h2>
          <dl className="mt-2 grid gap-1 sm:grid-cols-2">
            <div>
              <dt className="text-slate-500">Accepted readings</dt>
              <dd className="font-medium">{ingestionSummary.acceptedReadingCount}</dd>
            </div>
            <div>
              <dt className="text-slate-500">Failures (24h)</dt>
              <dd className="font-medium">{ingestionSummary.failureCountLast24Hours}</dd>
            </div>
            <div>
              <dt className="text-slate-500">Latest ingest lag</dt>
              <dd className="font-medium">
                {ingestionSummary.latestIngestLagSeconds != null
                  ? `${ingestionSummary.latestIngestLagSeconds}s`
                  : "—"}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Last received</dt>
              <dd className="font-medium">
                {ingestionSummary.lastReadingReceivedAt
                  ? new Date(ingestionSummary.lastReadingReceivedAt).toLocaleString()
                  : "—"}
              </dd>
            </div>
            <div>
              <dt className="text-slate-500">Communication</dt>
              <dd className="font-medium">
                {ingestionSummary.communicationStatus ?? "—"}
                {ingestionSummary.offlineThresholdHours != null
                  ? ` (threshold ${ingestionSummary.offlineThresholdHours}h)`
                  : null}
              </dd>
            </div>
          </dl>
        </section>
      ) : null}

      <section>
        <h2 className="text-lg font-medium text-slate-800">Recent readings</h2>
        {readings.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Measured</th>
                <th className="py-2">Value</th>
                <th className="py-2">Channel</th>
                <th className="py-2">Status</th>
              </tr>
            </thead>
            <tbody>
              {readings.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{new Date(row.measuredAt).toLocaleString()}</td>
                  <td className="py-2">
                    {row.readingValue} {row.readingUnit}
                  </td>
                  <td className="py-2 font-mono text-xs">{row.ingestionChannel ?? "HTTP_API"}</td>
                  <td className="py-2">{row.validationStatus}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No readings ingested yet.</p>
        ) : null}
      </section>

      <section>
        <h2 className="text-lg font-medium text-slate-800">Recent ingestion failures</h2>
        {ingestionFailures.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Received</th>
                <th className="py-2">Code</th>
                <th className="py-2">Detail</th>
              </tr>
            </thead>
            <tbody>
              {ingestionFailures.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{new Date(row.receivedAt).toLocaleString()}</td>
                  <td className="py-2 font-mono text-xs">{row.failureCode}</td>
                  <td className="py-2">{row.failureDetail}</td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No rejected ingest attempts recorded.</p>
        ) : null}
      </section>

      <section>
        <h2 className="text-lg font-medium text-slate-800">Credentials</h2>
        {credentials.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Type</th>
                <th className="py-2">Created</th>
                <th className="py-2">Revoked</th>
                <th className="py-2">Actions</th>
              </tr>
            </thead>
            <tbody>
              {credentials.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{row.credentialType}</td>
                  <td className="py-2">{new Date(row.createdAt).toLocaleString()}</td>
                  <td className="py-2">
                    {row.revokedAt ? new Date(row.revokedAt).toLocaleString() : "—"}
                  </td>
                  <td className="py-2">
                    {tenantId && !row.revokedAt ? (
                      <button
                        type="button"
                        className="text-amber-700 hover:underline"
                        onClick={() => {
                          void revokeDeviceCredential(tenantId, deviceId, row.id)
                            .then(() =>
                              listDeviceCredentials(tenantId, deviceId).then(setCredentials),
                            )
                            .catch((err) =>
                              setError(err instanceof Error ? err.message : "Revoke failed"),
                            );
                        }}
                      >
                        Revoke
                      </button>
                    ) : null}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No credentials provisioned.</p>
        ) : null}
      </section>
    </div>
  );
}