"use client";

import { fetchMyTenants } from "@/lib/api/tenants";
import { clearDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { useActiveTenantId } from "@/lib/hooks/use-tenant";
import { useQuery } from "@tanstack/react-query";
import { Building2, Check, X } from "lucide-react";
import { useEffect, useMemo, useState } from "react";

const UUID_REGEX =
  /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

export function ActiveTenantPicker() {
  const activeTenantId = useActiveTenantId();
  const [manualInput, setManualInput] = useState("");
  const [manualOpen, setManualOpen] = useState(false);

  const membershipsQuery = useQuery({
    queryKey: ["my-tenants"],
    queryFn: fetchMyTenants,
    retry: false,
  });

  const memberships = useMemo(
    () => membershipsQuery.data ?? [],
    [membershipsQuery.data],
  );

  useEffect(() => {
    if (!membershipsQuery.isSuccess || memberships.length === 0) {
      return;
    }
    const valid = activeTenantId && memberships.some((m) => m.tenantId === activeTenantId);
    if (!valid) {
      setDevTenantId(memberships[0].tenantId);
    }
  }, [activeTenantId, memberships, membershipsQuery.isSuccess]);

  if (memberships.length > 0) {
    const selectedValue = memberships.some((m) => m.tenantId === activeTenantId)
      ? (activeTenantId ?? memberships[0].tenantId)
      : memberships[0].tenantId;

    return (
      <div className="flex items-center gap-1.5">
        <Building2 className="hidden h-4 w-4 shrink-0 text-slate-400 sm:block" aria-hidden="true" />
        <select
          aria-label="Active tenant"
          className="w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-800 focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500"
          value={selectedValue}
          onChange={(event) => setDevTenantId(event.target.value)}
        >
          {memberships.map((row) => (
            <option key={row.tenantId} value={row.tenantId}>
              {row.tenantName} ({row.tenantCode})
            </option>
          ))}
        </select>
      </div>
    );
  }

  if (membershipsQuery.isLoading) {
    return (
      <span className="text-xs text-slate-400" aria-live="polite">
        Loading tenants...
      </span>
    );
  }

  if (manualOpen) {
    const trimmed = manualInput.trim();
    const isValid = UUID_REGEX.test(trimmed);
    return (
      <form
        className="flex items-center gap-1"
        onSubmit={(e) => {
          e.preventDefault();
          if (isValid) {
            setDevTenantId(trimmed);
            setManualOpen(false);
          }
        }}
      >
        <input
          type="text"
          aria-label="Tenant UUID"
          value={manualInput}
          onChange={(e) => setManualInput(e.target.value)}
          placeholder="Tenant UUID"
          className="w-36 rounded-md border border-slate-300 bg-white px-2 py-1 text-xs text-slate-900 focus:border-sky-500 focus:outline-none sm:w-48"
        />
        <button
          type="submit"
          disabled={!isValid}
          className="rounded-md bg-sky-700 p-1 text-white hover:bg-sky-800 disabled:opacity-40"
          aria-label="Apply tenant UUID"
        >
          <Check className="h-3.5 w-3.5" />
        </button>
        <button
          type="button"
          onClick={() => setManualOpen(false)}
          className="rounded-md p-1 text-slate-500 hover:bg-slate-100"
          aria-label="Cancel tenant UUID input"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      </form>
    );
  }

  return (
    <div className="flex items-center gap-1.5">
      <button
        type="button"
        onClick={() => {
          setManualInput(activeTenantId ?? "");
          setManualOpen(true);
        }}
        className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 bg-white px-2.5 py-1 text-xs font-medium text-slate-700 hover:bg-slate-50"
        title={activeTenantId ? `Active tenant: ${activeTenantId}` : "Set tenant UUID"}
      >
        <Building2 className="h-3.5 w-3.5 text-slate-400" />
        <span className="truncate">
          {activeTenantId ? `Tenant ${activeTenantId.slice(0, 8)}…` : "Set tenant"}
        </span>
      </button>
      {activeTenantId ? (
        <button
          type="button"
          onClick={() => clearDevTenantId()}
          className="rounded p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          aria-label="Clear active tenant"
        >
          <X className="h-3.5 w-3.5" />
        </button>
      ) : null}
    </div>
  );
}
