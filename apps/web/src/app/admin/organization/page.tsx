"use client";

import { OrganizationSelector } from "@/components/organization/organization-selector";
import {
  createOrganizationLevel,
  createOrganizationUnit,
  listOrganizationLevels,
  listOrganizationUnits,
  type OrganizationLevel,
  type OrganizationUnit,
} from "@/lib/api/organization";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { ActiveTenantPicker } from "@/components/tenant/active-tenant-picker";
import { hasPermission, Permission } from "@/lib/permissions";
import { useCallback, useEffect, useState } from "react";

export default function OrganizationAdminPage() {
  const [tenantInput, setTenantInput] = useState("");
  const [tenantId, setTenantId] = useState<string | null>(null);
  const [levels, setLevels] = useState<OrganizationLevel[]>([]);
  const [units, setUnits] = useState<OrganizationUnit[]>([]);
  const [selectedUnitId, setSelectedUnitId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [levelName, setLevelName] = useState("");
  const [levelCode, setLevelCode] = useState("");
  const [levelDepth, setLevelDepth] = useState("1");
  const [parentLevelId, setParentLevelId] = useState("");
  const [unitName, setUnitName] = useState("");
  const [unitCode, setUnitCode] = useState("");
  const [unitLevelId, setUnitLevelId] = useState("");
  const [unitParentId, setUnitParentId] = useState("");
  /** null = permissions unknown (dev fallback — show actions); otherwise backend catalog */
  const [permissionCodes, setPermissionCodes] = useState<string[] | null>(null);

  const loadData = useCallback(async (activeTenantId: string) => {
    setLoading(true);
    setError(null);
    try {
      const [levelRows, unitRows, permissionsResult] = await Promise.all([
        listOrganizationLevels(activeTenantId),
        listOrganizationUnits(activeTenantId),
        fetchCurrentUserPermissions(activeTenantId).catch(() => null),
      ]);
      setLevels(levelRows);
      setUnits(unitRows);
      setPermissionCodes(
        permissionsResult ? permissionsResult.permissionCodes : null,
      );
    } catch (loadError) {
      setLevels([]);
      setUnits([]);
      setPermissionCodes(null);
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

  const canManageOrganization =
    permissionCodes === null ||
    hasPermission(permissionCodes, Permission.organizationManage);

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
          Lists configured levels and units for the active tenant. Create actions
          appear only when you hold{" "}
          <code className="rounded bg-slate-100 px-1">organization.manage</code>{" "}
          (from <code className="rounded bg-slate-100 px-1">/users/me/permissions</code>
          ).
        </p>
      </div>

      <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm space-y-4">
        <ActiveTenantPicker
          onTenantSelected={(id) => {
            setTenantInput(id);
            setTenantId(id);
            void loadData(id);
          }}
        />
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
            {canManageOrganization ? (
              <form
                className="mt-4 grid gap-2 rounded-md border border-slate-100 bg-slate-50 p-3 text-sm sm:grid-cols-2"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (!tenantId) return;
                  const depth = Number.parseInt(levelDepth, 10);
                  void (async () => {
                    try {
                      await createOrganizationLevel(tenantId, {
                        name: levelName,
                        code: levelCode,
                        depth,
                        allowedParentLevelIds:
                          depth > 1 && parentLevelId ? [parentLevelId] : undefined,
                      });
                      setLevelName("");
                      setLevelCode("");
                      await loadData(tenantId);
                    } catch (submitError) {
                      setError(
                        submitError instanceof Error
                          ? submitError.message
                          : "Create level failed",
                      );
                    }
                  })();
                }}
              >
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  placeholder="Level name"
                  value={levelName}
                  onChange={(e) => setLevelName(e.target.value)}
                  required
                />
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  placeholder="Code"
                  value={levelCode}
                  onChange={(e) => setLevelCode(e.target.value)}
                  required
                />
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  placeholder="Depth"
                  type="number"
                  min={1}
                  value={levelDepth}
                  onChange={(e) => setLevelDepth(e.target.value)}
                  required
                />
                <select
                  className="rounded border border-slate-300 px-2 py-1"
                  value={parentLevelId}
                  onChange={(e) => setParentLevelId(e.target.value)}
                  disabled={Number.parseInt(levelDepth, 10) <= 1}
                >
                  <option value="">Parent level (depth &gt; 1)</option>
                  {levels.map((level) => (
                    <option key={level.id} value={level.id}>
                      {level.code} (depth {level.depth})
                    </option>
                  ))}
                </select>
                <button
                  type="submit"
                  className="rounded bg-sky-700 px-3 py-1 text-white sm:col-span-2"
                >
                  Add level
                </button>
              </form>
            ) : (
              <p className="mt-3 text-sm text-slate-500">
                You have read-only organization access for this tenant.
              </p>
            )}
            {levels.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">No levels configured yet.</p>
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
              Organization units ({units.length})
            </h2>
            {canManageOrganization ? (
              <form
                className="mt-4 grid gap-2 rounded-md border border-slate-100 bg-slate-50 p-3 text-sm sm:grid-cols-2"
                onSubmit={(event) => {
                  event.preventDefault();
                  if (!tenantId || !unitLevelId) return;
                  void (async () => {
                    try {
                      await createOrganizationUnit(tenantId, {
                        levelId: unitLevelId,
                        parentId: unitParentId || null,
                        name: unitName,
                        code: unitCode,
                        description: "",
                      });
                      setUnitName("");
                      setUnitCode("");
                      await loadData(tenantId);
                    } catch (submitError) {
                      setError(
                        submitError instanceof Error
                          ? submitError.message
                          : "Create unit failed",
                      );
                    }
                  })();
                }}
              >
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  placeholder="Unit name"
                  value={unitName}
                  onChange={(e) => setUnitName(e.target.value)}
                  required
                />
                <input
                  className="rounded border border-slate-300 px-2 py-1"
                  placeholder="Unit code"
                  value={unitCode}
                  onChange={(e) => setUnitCode(e.target.value)}
                  required
                />
                <select
                  className="rounded border border-slate-300 px-2 py-1"
                  value={unitLevelId}
                  onChange={(e) => setUnitLevelId(e.target.value)}
                  required
                >
                  <option value="">Level</option>
                  {levels.map((level) => (
                    <option key={level.id} value={level.id}>
                      {level.code}
                    </option>
                  ))}
                </select>
                <select
                  className="rounded border border-slate-300 px-2 py-1"
                  value={unitParentId}
                  onChange={(e) => setUnitParentId(e.target.value)}
                >
                  <option value="">Parent unit (optional for root)</option>
                  {units.map((unit) => (
                    <option key={unit.id} value={unit.id}>
                      {unit.code}
                    </option>
                  ))}
                </select>
                <button
                  type="submit"
                  className="rounded bg-sky-700 px-3 py-1 text-white sm:col-span-2"
                  disabled={levels.length === 0}
                >
                  Add unit
                </button>
              </form>
            ) : null}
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