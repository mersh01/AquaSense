"use client";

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
  const [error, setError] = useState<string | null>(null);
  const [serialNumber, setSerialNumber] = useState("");
  const [externalDeviceId, setExternalDeviceId] = useState("");
  const [modelId, setModelId] = useState("");

  const load = useCallback(async (activeTenantId: string) => {
    setError(null);
    try {
      const [page, modelList, permissions] = await Promise.all([
        listDevices(activeTenantId),
        listDeviceModels(activeTenantId),
        fetchCurrentUserPermissions(activeTenantId).catch(() => null),
      ]);
      setDevices(page.content);
      setModels(modelList);
      if (modelList[0] && !modelId) {
        setModelId(modelList[0].id);
      }
      setCanCreate(
        permissions === null || hasPermission(permissions.permissionCodes, Permission.deviceCreate),
      );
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
                      className="text-sky-700 hover:underline"
                      onClick={() => {
                        const connectionId = window.prompt("Service connection UUID");
                        if (!connectionId) {
                          return;
                        }
                        void installDevice(tenantId, row.id, connectionId.trim())
                          .then(() => load(tenantId))
                          .catch((err) =>
                            setError(err instanceof Error ? err.message : "Install failed"),
                          );
                      }}
                    >
                      Install
                    </button>
                  ) : null}{" "}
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