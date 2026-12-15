"use client";

import {
  fetchConnectionStatusHistory,
  type ConnectionStatusHistory,
} from "@/lib/api/connections";
import { listConnectionInstallations, type DeviceInstallation } from "@/lib/api/devices";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import Link from "next/link";
import { useParams } from "next/navigation";
import { useEffect, useState } from "react";

export default function ConnectionDetailPage() {
  const params = useParams();
  const connectionId = typeof params.connectionId === "string" ? params.connectionId : "";
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [installations, setInstallations] = useState<DeviceInstallation[]>([]);
  const [history, setHistory] = useState<ConnectionStatusHistory[]>([]);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    const id = getDevTenantId();
    setTenantId(id);
    if (!id || !connectionId) {
      return;
    }
    void Promise.all([
      listConnectionInstallations(id, connectionId),
      fetchConnectionStatusHistory(id, connectionId),
    ])
      .then(([inst, hist]) => {
        setInstallations(inst);
        setHistory(hist);
      })
      .catch((loadError) =>
        setError(loadError instanceof Error ? loadError.message : "Failed to load"),
      );
  }, [connectionId]);

  return (
    <div className="space-y-6">
      <Link href="/admin/connections" className="text-sm text-sky-700 hover:underline">
        ← Connections
      </Link>
      <h1 className="text-xl font-semibold text-slate-900">Service connection</h1>
      <p className="font-mono text-xs text-slate-500">{connectionId}</p>
      {error ? <p className="text-sm text-red-700">{error}</p> : null}
      {!tenantId ? <p className="text-sm text-slate-600">Select a tenant in the header.</p> : null}

      <section>
        <h2 className="text-lg font-medium text-slate-800">Meter installation history</h2>
        {installations.length > 0 ? (
          <ul className="mt-2 space-y-1 text-sm text-slate-700">
            {installations.map((row) => (
              <li key={row.id}>
                <Link href={`/admin/devices/${row.deviceId}`} className="text-sky-800 hover:underline">
                  Device {row.deviceId}
                </Link>{" "}
                — {row.installationStatus}
                {row.notes ? ` (${row.notes})` : ""}
              </li>
            ))}
          </ul>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No device installations linked.</p>
        ) : null}
      </section>

      <section>
        <h2 className="text-lg font-medium text-slate-800">Status history</h2>
        {history.length > 0 ? (
          <ul className="mt-2 space-y-1 text-sm text-slate-600">
            {history.map((entry) => (
              <li key={entry.id}>
                {entry.fromStatus ?? "—"} → {entry.toStatus}
                {entry.notes ? ` (${entry.notes})` : ""}
              </li>
            ))}
          </ul>
        ) : tenantId ? (
          <p className="mt-2 text-sm text-slate-500">No status changes recorded.</p>
        ) : null}
      </section>
    </div>
  );
}