"use client";

import { OrganizationSelector } from "@/components/organization/organization-selector";
import {
  listOrganizationLevels,
  listOrganizationUnits,
  type OrganizationLevel,
  type OrganizationUnit,
} from "@/lib/api/organization";
import { getDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { useCallback, useEffect, useState } from "react";

export default function OrganizationAdminPage() {
  const [tenantInput, setTenantInput] = useState("");
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [levels, setLevels] = useState<OrganizationLevel[]>([]);
  const [units, setUnits] = useState<OrganizationUnit[]>([]);
  const [selectedUnitId, setSelectedUnitId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const loadData = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const [levelRows, unitRows] = await Promise.all([
        listOrganizationLevels(activeTenantId),
        listOrganizationUnits(activeTenantId),
      ]);
      setLevels(levelRows);
      setUnits(unitRows);
    } catch (loadError) {
      setLevels([]);
      setUnits([]);
      setError(
        loadError instanceof Error ? loadError.message : "Failed to load data",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    const stored = getDevTenantId();
    if (stored) {
      setTenantInput(stored);
      setTenantId(stored);
      void loadData(stored);
    }
  }, [loadData]);

  function applyTenant() {
    const trimmed = tenantInput.trim();
    if (!trimmed) {
      setError("Enter a tenant UUID (create one via platform API first).");
      return;
    }
    setDevTenantId(trimmed);
    setTenantId(trimmed);
    void loadData(trimmed);
  }

  return (
    <div className="space-y-6">
      <div className="space-y-2">
        <h1 className="text-2xl font-semibold text-slate-900">
          Organization hierarchy
        </h1>
        <p className="max-w-2xl text-sm text-slate-600">
          Phase 2 admin view — lists configured levels and units for the active
          tenant. Uses the Next.js API proxy with dev{" "}
          <code className="rounded bg-slate-100 px-1">tenant-admin</code>{" "}
          credentials.
        </p>
      </div>

      <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
        <label
          htmlFor="tenant-id"
          className="text-sm font-medium text-slate-800"
        >
          Active tenant ID
        </label>
        <div className="mt-2 flex flex-col gap-2 sm:flex-row">
          <input
            id="tenant-id"
            className="flex-1 rounded-md border border-slate-300 px-3 py-2 text-sm"
            placeholder="018f0000-0000-7000-8000-000000000001"
            value={tenantInput}
            onChange={(event) => setTenantInput(event.target.value)}
          />
          <button
            type="button"
            className="rounded-md bg-sky-700 px-4 py-2 text-sm font-medium text-white hover:bg-sky-800"
            onClick={applyTenant}
          >
            Load
          </button>
        </div>
      </div>

      {error ? (
        <p className="text-sm text-red-700" role="alert">
          {error}
        </p>
      ) : null}

      {loading ? <p className="text-sm text-slate-500">Loading…</p> : null}

      {tenantId && !loading ? (
        <>
          <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <h2 className="text-sm font-medium text-slate-800">
              Organization levels ({levels.length})
            </h2>
            {levels.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">
                No levels yet — create via API or future form.
              </p>
            ) : (
              <ul className="mt-3 divide-y divide-slate-100 text-sm">
                {levels.map((level) => (
                  <li key={level.id} className="flex justify-between py-2">
                    <span>
                      {level.name}{" "}
                      <span className="text-slate-500">({level.code})</span>
                    </span>
                    <span className="text-slate-500">depth {level.depth}</span>
                  </li>
                ))}
              </ul>
            )}
          </div>

          <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
            <h2 className="text-sm font-medium text-slate-800">
              Organization selector
            </h2>
            <p className="mt-1 text-xs text-slate-500">
              Reusable component for scoped features (billing, CRM, etc.).
            </p>
            <div className="mt-3 max-w-md">
              <OrganizationSelector
                units={units}
                value={selectedUnitId}
                onChange={setSelectedUnitId}
                disabled={units.length === 0}
              />
            </div>
            {selectedUnitId ? (
              <p className="mt-2 text-xs text-slate-600">
                Selected unit ID: {selectedUnitId}
              </p>
            ) : null}
          </div>
        </>
      ) : null}
    </div>
  );
}