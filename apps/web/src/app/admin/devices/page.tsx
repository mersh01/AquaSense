"use client";

import { listConnections, type ServiceConnection } from "@/lib/api/connections";
import {
  listDeviceModels,
  listDevices,
  installDevice,
  provisionDeviceCredential,
  registerDevice,
  type Device,
  type DeviceModel,
} from "@/lib/api/devices";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useCallback, useEffect, useState } from "react";

export default function DevicesAdminPage() {
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [devices, setDevices] = useState<Device[]>([]);
  const [models, setModels] = useState<DeviceModel[]>([]);
  const [canCreate, setCanCreate] = useState(false);
  const [canInstall, setCanInstall] = useState(false);
  const [connections, setConnections] = useState<ServiceConnection[]>([]);
  const [installDeviceId, setInstallDeviceId] = useState("");
  const [installConnectionId, setInstallConnectionId] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [serialNumber, setSerialNumber] = useState("");
  const [externalDeviceId, setExternalDeviceId] = useState("");
  const [modelId, setModelId] = useState("");

  const load = useCallback(async (activeTenantId: string) => {
    setError(null);
    try {
      const [page, modelList, permissions, connectionPage] = await Promise.all([
        listDevices(activeTenantId),
        listDeviceModels(activeTenantId),
        fetchCurrentUserPermissions(activeTenantId).catch(() => null),
        listConnections(activeTenantId, 0, 50).catch(() => ({ content: [] })),
      ]);
      setDevices(page.content);
      setModels(modelList);
      setConnections(connectionPage.content);
      if (modelList[0] && !modelId) {
        setModelId(modelList[0].id);
      }
      const codes = permissions?.permissionCodes ?? [];
      setCanCreate(permissions === null || hasPermission(codes, Permission.deviceCreate));
      setCanInstall(permissions === null || hasPermission(codes, Permission.deviceInstall));
    } catch (loadError) {
      setDevices([]);
      setError(loadError instanceof Error ? loadError.message : "Failed to load");
    }
  }, [modelId]);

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
      <h1 className="text-2xl font-semibold text-slate-900">Devices</h1>
      {!tenantId ? (
        <p className="text-sm text-slate-600">Select a tenant in the header.</p>
      ) : null}
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {tenantId && canInstall && devices.length > 0 && connections.length > 0 ? (
        <form
          className="grid gap-2 rounded-lg border border-sky-200 bg-sky-50/50 p-4 text-sm sm:grid-cols-2"
          onSubmit={(event) => {
            event.preventDefault();
            if (!installDeviceId || !installConnectionId) {
              return;
            }
            void installDevice(tenantId, installDeviceId, installConnectionId)
              .then(() => load(tenantId))
              .catch((err) => setError(err instanceof Error ? err.message : "Install failed"));
          }}
        >
          <h2 className="sm:col-span-2 text-base font-medium text-slate-800">Install on connection</h2>
          <label>
            <span className="mb-1 block text-slate-600">Device</span>
            <select
              className="w-full rounded border border-slate-300 px-2 py-1.5"
              value={installDeviceId}
              onChange={(e) => setInstallDeviceId(e.target.value)}
            >
              <option value="">Select…</option>
              {devices.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.serialNumber} ({d.externalDeviceId})
                </option>
              ))}
            </select>
          </label>
          <label>
            <span className="mb-1 block text-slate-600">Service connection</span>
            <select
              className="w-full rounded border border-slate-300 px-2 py-1.5"
              value={installConnectionId}
              onChange={(e) => setInstallConnectionId(e.target.value)}
            >
              <option value="">Select…</option>
              {connections.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.connectionNumber} — {c.serviceAddress ?? c.id.slice(0, 8)}
                </option>
              ))}
            </select>
          </label>
          <button
            type="submit"
            className="sm:col-span-2 w-fit rounded bg-sky-800 px-3 py-1.5 text-white hover:bg-sky-900"
          >
            Install meter
          </button>
        </form>
      ) : null}
      {tenantId && canCreate ? (
        <form
          className="grid gap-2 rounded-lg border border-slate-200 bg-white p-4 text-sm sm:grid-cols-2"
          onSubmit={(event) => {
            event.preventDefault();
            void (async () => {
              try {
                await registerDevice(tenantId, {
                  deviceModelId: modelId,
                  serialNumber,
                  externalDeviceId,
                });
                setSerialNumber("");
                setExternalDeviceId("");
                await load(tenantId);
              } catch (submitError) {
                setError(submitError instanceof Error ? submitError.message : "Register failed");
              }
            })();
          }}
        >
          <select
            className="rounded border border-slate-300 px-2 py-1 sm:col-span-2"
            value={modelId}
            onChange={(e) => setModelId(e.target.value)}
            required
          >
            {models.map((m) => (
              <option key={m.id} value={m.id}>
                {m.manufacturer} {m.modelName} ({m.protocol})
              </option>
            ))}
          </select>
          <input
            className="rounded border border-slate-300 px-2 py-1"
            placeholder="Serial number"
            value={serialNumber}
            onChange={(e) => setSerialNumber(e.target.value)}
            required
          />
          <input
            className="rounded border border-slate-300 px-2 py-1"
            placeholder="External / MQTT device id"
            value={externalDeviceId}
            onChange={(e) => setExternalDeviceId(e.target.value)}
            required
          />
          <button
            type="submit"
            className="rounded bg-sky-700 px-3 py-1 text-white sm:col-span-2"
          >
            Register device
          </button>
        </form>
      ) : null}
      {devices.length > 0 ? (
        <table className="w-full border-collapse text-sm">
          <thead>
            <tr className="border-b text-left text-slate-600">
              <th className="py-2">Serial</th>
              <th className="py-2">External ID</th>
              <th className="py-2">Status</th>
              <th className="py-2">Actions</th>
            </tr>
          </thead>
          <tbody>
            {devices.map((row) => (
              <tr key={row.id} className="border-b border-slate-100">
                <td className="py-2">
                  <Link
                    href={`/admin/devices/${row.id}`}
                    className="text-sky-800 hover:underline"
                  >
                    {row.serialNumber}
                  </Link>
                </td>
                <td className="py-2 font-mono text-xs">{row.externalDeviceId}</td>
                <td className="py-2">{row.status}</td>
                <td className="py-2">
                  {tenantId ? (
                    <button
                      type="button"
                      className="text-slate-600 hover:underline"
                      onClick={() => {
                        void provisionDeviceCredential(tenantId, row.id)
                          .then(() => load(tenantId))
                          .catch((err) =>
                            setError(err instanceof Error ? err.message : "Provision failed"),
                          );
                      }}
                    >
                      Provision
                    </button>
                  ) : null}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : tenantId ? (
        <p className="text-sm text-slate-500">No devices registered.</p>
      ) : null}
    </div>
  );
}