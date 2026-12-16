"use client";

import {
  getDevice,
  listDeviceCredentials,
  listDeviceInstallations,
  revokeDeviceCredential,
  updateDeviceInstallLocation,
  type Device,
  type DeviceCredential,
  type DeviceInstallation,
} from "@/lib/api/devices";
import { syncDeviceToMap } from "@/lib/api/gis";
import { uploadTenantFile } from "@/lib/api/files";
import { linkSerialUnitToDevice, listSerialUnits, type SerialUnit } from "@/lib/api/inventory";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { hasPermission, Permission } from "@/lib/permissions";
import {
  approveManualReading,
  discardIngestionFailure,
  getIngestionSummary,
  listIngestionFailures,
  listManualReadings,
  listMeterReadings,
  replayIngestionFailure,
  rejectManualReading,
  submitManualReading,
  type IngestionFailure,
  type ManualMeterReadingSubmission,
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
  const [manualReadings, setManualReadings] = useState<ManualMeterReadingSubmission[]>([]);
  const [canSubmitManual, setCanSubmitManual] = useState(false);
  const [canApproveManual, setCanApproveManual] = useState(false);
  const [manualValue, setManualValue] = useState("");
  const [manualUnit, setManualUnit] = useState("m3");
  const [manualNotes, setManualNotes] = useState("");
  const [manualEvidenceUri, setManualEvidenceUri] = useState("");
  const [submittingManual, setSubmittingManual] = useState(false);
  const [canReplayIngestion, setCanReplayIngestion] = useState(false);
  const [replayTargetId, setReplayTargetId] = useState<string | null>(null);
  const [replayValue, setReplayValue] = useState("");
  const [replayUnit, setReplayUnit] = useState("m3");
  const [replayMeasuredAt, setReplayMeasuredAt] = useState("");
  const [replayMessageId, setReplayMessageId] = useState("");
  const [replayBusy, setReplayBusy] = useState(false);
  const [canUpdateDevice, setCanUpdateDevice] = useState(false);
  const [canSyncMap, setCanSyncMap] = useState(false);
  const [installLat, setInstallLat] = useState("");
  const [installLon, setInstallLon] = useState("");
  const [error, setError] = useState<string | null>(null);

  async function refreshTelemetry(id: string) {
    const [readingPage, summary, manualPage, failurePage] = await Promise.all([
      listMeterReadings(id, { deviceId }),
      getIngestionSummary(id, deviceId),
      listManualReadings(id, deviceId),
      listIngestionFailures(id, deviceId),
    ]);
    setReadings(readingPage.content);
    setIngestionSummary(summary);
    setManualReadings(manualPage.content);
    setIngestionFailures(failurePage.content);
  }

  function openReplayForm(row: IngestionFailure) {
    const payload = row.quarantinePayload ?? {};
    const rawValue = payload.readingValue;
    const suggestedValue =
      typeof rawValue === "number"
        ? rawValue < 0
          ? 0
          : rawValue
        : "";
    setReplayValue(suggestedValue === "" ? "" : String(suggestedValue));
    setReplayUnit(typeof payload.readingUnit === "string" ? payload.readingUnit : "m3");
    const measured =
      typeof payload.measuredAt === "string" ? payload.measuredAt : row.receivedAt;
    setReplayMeasuredAt(measured ? measured.slice(0, 16) : "");
    const baseMsg = row.messageId ?? `msg-${row.id.slice(0, 8)}`;
    setReplayMessageId(`${baseMsg}-replay`);
    setReplayTargetId(row.id);
  }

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
      listManualReadings(id, deviceId).catch(() => ({ content: [], page: 0, size: 10, totalElements: 0, totalPages: 0 })),
      fetchCurrentUserPermissions(id).catch(() => null),
    ])
      .then(async ([dev, inst, creds, readingPage, failurePage, summary, manualPage, permissions]) => {
        setDevice(dev);
        setInstallations(inst);
        setCredentials(creds);
        setReadings(readingPage.content);
        setIngestionFailures(failurePage.content);
        setIngestionSummary(summary);
        setManualReadings(manualPage.content);
        setCanSubmitManual(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.telemetryManualSubmit),
        );
        setCanApproveManual(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.telemetryManualApprove),
        );
        setCanReplayIngestion(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.telemetryReplay),
        );
        setCanUpdateDevice(
          permissions === null ||
            hasPermission(permissions.permissionCodes, Permission.deviceUpdate),
        );
        setCanSyncMap(
          permissions !== null &&
            hasPermission(permissions.permissionCodes, Permission.gisAssetManage),
        );
        if (dev.installLatitude != null) setInstallLat(String(dev.installLatitude));
        if (dev.installLongitude != null) setInstallLon(String(dev.installLongitude));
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

      <section className="space-y-3">
        <h2 className="text-lg font-medium text-slate-800">Manual readings</h2>
        {tenantId && canSubmitManual ? (
          <form
            className="grid gap-3 rounded-lg border border-slate-200 bg-white p-4 sm:grid-cols-2"
            onSubmit={(event) => {
              event.preventDefault();
              const parsed = Number(manualValue);
              if (!Number.isFinite(parsed) || parsed < 0 || !manualEvidenceUri.trim()) {
                setError("Enter a non-negative reading value and upload or provide an evidence URI.");
                return;
              }
              setSubmittingManual(true);
              setError(null);
              void submitManualReading(tenantId, {
                deviceId,
                readingValue: parsed,
                readingUnit: manualUnit,
                measuredAt: new Date().toISOString(),
                evidenceStorageUri: manualEvidenceUri.trim(),
                evidenceNotes: manualNotes.trim() || undefined,
              })
                .then(async () => {
                  setManualValue("");
                  setManualNotes("");
                  setManualEvidenceUri("");
                  await refreshTelemetry(tenantId);
                })
                .catch((err) =>
                  setError(err instanceof Error ? err.message : "Failed to submit manual reading"),
                )
                .finally(() => setSubmittingManual(false));
            }}
          >
            <div>
              <label className="block text-xs font-medium text-slate-600">Reading value</label>
              <input
                type="number"
                step="0.001"
                min="0"
                required
                value={manualValue}
                onChange={(e) => setManualValue(e.target.value)}
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5 text-sm"
                placeholder="e.g. 125.4"
              />
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-600">Unit</label>
              <select
                value={manualUnit}
                onChange={(e) => setManualUnit(e.target.value)}
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5 text-sm"
              >
                <option value="m3">m3</option>
                <option value="L">L</option>
                <option value="gal">gal</option>
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-600">Evidence photo</label>
              <input
                type="file"
                accept="image/*,.pdf"
                className="mt-1 block w-full text-xs text-slate-600"
                onChange={(e) => {
                  const file = e.target.files?.[0];
                  if (!file || !tenantId) return;
                  setError(null);
                  void uploadTenantFile(tenantId, file)
                    .then((uploaded) => setManualEvidenceUri(uploaded.storageUri))
                    .catch((err) =>
                      setError(err instanceof Error ? err.message : "Evidence upload failed"),
                    );
                }}
              />
              {manualEvidenceUri ? (
                <p className="mt-1 truncate font-mono text-xs text-emerald-700">{manualEvidenceUri}</p>
              ) : null}
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-600">Evidence notes</label>
              <input
                type="text"
                value={manualNotes}
                onChange={(e) => setManualNotes(e.target.value)}
                className="mt-1 w-full rounded border border-slate-300 px-2 py-1.5 text-sm"
                placeholder="Field register inspection note"
              />
            </div>
            <div className="sm:col-span-2">
              <button
                type="submit"
                disabled={submittingManual}
                className="rounded bg-sky-700 px-3 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
              >
                {submittingManual ? "Submitting..." : "Submit manual reading"}
              </button>
            </div>
          </form>
        ) : null}
        {manualReadings.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Submitted</th>
                <th className="py-2">Reading</th>
                <th className="py-2">Approval</th>
                <th className="py-2">Evidence</th>
                <th className="py-2">Actions</th>
              </tr>
            </thead>
            <tbody>
              {manualReadings.map((row) => (
                <tr key={row.id} className="border-b border-slate-100">
                  <td className="py-2">{new Date(row.submittedAt).toLocaleString()}</td>
                  <td className="py-2">
                    {row.readingValue ?? "—"} {row.readingUnit ?? ""}
                  </td>
                  <td className="py-2">{row.approvalStatus}</td>
                  <td className="py-2 font-mono text-xs">{row.evidenceStorageUri}</td>
                  <td className="py-2">
                    {tenantId && canApproveManual && row.approvalStatus === "PENDING" ? (
                      <div className="flex gap-2">
                        <button
                          type="button"
                          className="text-emerald-700 hover:underline"
                          onClick={() => {
                            void approveManualReading(tenantId, row.id)
                              .then(() => refreshTelemetry(tenantId))
                              .catch((err) =>
                                setError(err instanceof Error ? err.message : "Approve failed"),
                              );
                          }}
                        >
                          Approve
                        </button>
                        <button
                          type="button"
                          className="text-rose-700 hover:underline"
                          onClick={() => {
                            void rejectManualReading(tenantId, row.id, "Rejected by reviewer")
                              .then(() => refreshTelemetry(tenantId))
                              .catch((err) =>
                                setError(err instanceof Error ? err.message : "Reject failed"),
                              );
                          }}
                        >
                          Reject
                        </button>
                      </div>
                    ) : (
                      "—"
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="text-sm text-slate-500">No manual readings submitted yet.</p>
        ) : null}
      </section>

      {canUpdateDevice && tenantId && device ? (
        <section className="rounded-md border border-slate-200 p-4">
          <h2 className="text-lg font-medium text-slate-800">Install location (map sync)</h2>
          <p className="mt-1 text-sm text-slate-500">
            Coordinates from field install; saving auto-syncs the map when you have gis.asset.manage, or use
            Sync to map manually.
          </p>
          <div className="mt-3 flex flex-wrap gap-3 items-end">
            <label className="text-sm text-slate-600">
              Latitude
              <input
                type="text"
                value={installLat}
                onChange={(e) => setInstallLat(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <label className="text-sm text-slate-600">
              Longitude
              <input
                type="text"
                value={installLon}
                onChange={(e) => setInstallLon(e.target.value)}
                className="mt-1 block w-36 rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <button
              type="button"
              className="rounded-md bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-900"
              onClick={() => {
                const lat = Number.parseFloat(installLat);
                const lon = Number.parseFloat(installLon);
                if (Number.isNaN(lat) || Number.isNaN(lon)) {
                  setError("Install latitude and longitude must be valid numbers");
                  return;
                }
                void updateDeviceInstallLocation(tenantId, deviceId, {
                  latitude: lat,
                  longitude: lon,
                  locationSource: "FIELD_SURVEY",
                })
                  .then((updated) => {
                    setDevice(updated);
                    setError(null);
                  })
                  .catch((err) =>
                    setError(err instanceof Error ? err.message : "Install location save failed"),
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
                  void syncDeviceToMap(tenantId, deviceId).catch((err) =>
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

      <section>
        <h2 className="text-lg font-medium text-slate-800">Recent ingestion failures</h2>
        {ingestionFailures.length > 0 ? (
          <table className="mt-2 w-full border-collapse text-sm">
            <thead>
              <tr className="border-b text-left text-slate-600">
                <th className="py-2">Received</th>
                <th className="py-2">Code</th>
                <th className="py-2">Detail</th>
                <th className="py-2">Replay</th>
                {canReplayIngestion ? <th className="py-2">Actions</th> : null}
              </tr>
            </thead>
            <tbody>
              {ingestionFailures.map((row) => {
                const status = row.replayStatus ?? "QUARANTINED";
                const quarantined = status === "QUARANTINED";
                return (
                  <tr key={row.id} className="border-b border-slate-100 align-top">
                    <td className="py-2">{new Date(row.receivedAt).toLocaleString()}</td>
                    <td className="py-2 font-mono text-xs">{row.failureCode}</td>
                    <td className="py-2">{row.failureDetail}</td>
                    <td className="py-2 font-mono text-xs">{status}</td>
                    {canReplayIngestion ? (
                      <td className="py-2">
                        {quarantined && tenantId && device ? (
                          <div className="flex flex-wrap gap-2">
                            <button
                              type="button"
                              className="text-sky-700 hover:underline"
                              onClick={() => openReplayForm(row)}
                            >
                              Correct &amp; replay
                            </button>
                            <button
                              type="button"
                              className="text-slate-600 hover:underline"
                              onClick={() => {
                                void discardIngestionFailure(tenantId, row.id)
                                  .then(() => refreshTelemetry(tenantId))
                                  .catch((err) =>
                                    setError(err instanceof Error ? err.message : "Discard failed"),
                                  );
                              }}
                            >
                              Discard
                            </button>
                          </div>
                        ) : (
                          "—"
                        )}
                      </td>
                    ) : null}
                  </tr>
                );
              })}
            </tbody>
          </table>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No rejected ingest attempts recorded.</p>
        ) : null}
        {replayTargetId && tenantId && device && canReplayIngestion ? (
          <form
            className="mt-4 rounded-md border border-slate-200 bg-slate-50 p-4 grid gap-3 sm:grid-cols-2"
            onSubmit={(e) => {
              e.preventDefault();
              const value = Number.parseFloat(replayValue);
              if (Number.isNaN(value) || value < 0) {
                setError("Reading value must be a non-negative number");
                return;
              }
              const measuredIso = replayMeasuredAt
                ? new Date(replayMeasuredAt).toISOString()
                : new Date().toISOString();
              setReplayBusy(true);
              setError(null);
              void replayIngestionFailure(tenantId, replayTargetId, {
                externalDeviceId: device.externalDeviceId,
                messageId: replayMessageId.trim() || `replay-${Date.now()}`,
                readingValue: value,
                readingUnit: replayUnit,
                measuredAt: measuredIso,
              })
                .then(() => {
                  setReplayTargetId(null);
                  return refreshTelemetry(tenantId);
                })
                .catch((err) =>
                  setError(err instanceof Error ? err.message : "Replay failed"),
                )
                .finally(() => setReplayBusy(false));
            }}
          >
            <p className="sm:col-span-2 text-sm font-medium text-slate-800">
              Replay quarantined message (tenant-admin permission required)
            </p>
            <label className="text-sm text-slate-600">
              Reading value
              <input
                type="text"
                required
                value={replayValue}
                onChange={(ev) => setReplayValue(ev.target.value)}
                className="mt-1 block w-full rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <label className="text-sm text-slate-600">
              Unit
              <select
                value={replayUnit}
                onChange={(ev) => setReplayUnit(ev.target.value)}
                className="mt-1 block w-full rounded-md border border-slate-300 px-2 py-1.5"
              >
                <option value="m3">m3</option>
                <option value="L">L</option>
                <option value="gal">gal</option>
              </select>
            </label>
            <label className="text-sm text-slate-600">
              Measured at
              <input
                type="datetime-local"
                required
                value={replayMeasuredAt}
                onChange={(ev) => setReplayMeasuredAt(ev.target.value)}
                className="mt-1 block w-full rounded-md border border-slate-300 px-2 py-1.5"
              />
            </label>
            <label className="text-sm text-slate-600">
              Message ID (dedupe key)
              <input
                type="text"
                required
                value={replayMessageId}
                onChange={(ev) => setReplayMessageId(ev.target.value)}
                className="mt-1 block w-full rounded-md border border-slate-300 px-2 py-1.5 font-mono text-xs"
              />
            </label>
            <div className="sm:col-span-2 flex flex-wrap gap-2">
              <button
                type="submit"
                disabled={replayBusy}
                className="rounded-md bg-sky-700 px-4 py-1.5 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
              >
                {replayBusy ? "Replaying…" : "Submit replay"}
              </button>
              <button
                type="button"
                className="rounded-md border border-slate-300 px-4 py-1.5 text-sm text-slate-700"
                onClick={() => setReplayTargetId(null)}
              >
                Cancel
              </button>
            </div>
          </form>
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