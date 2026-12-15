"use client";

import { fetchMyTenants, type MyTenantMembership } from "@/lib/api/tenants";
import { getDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { useEffect, useState } from "react";

type ActiveTenantPickerProps = {
  onTenantSelected?: (tenantId: string) => void;
};

export function ActiveTenantPicker({ onTenantSelected }: ActiveTenantPickerProps) {
  const [memberships, setMemberships] = useState<MyTenantMembership[]>([]);
  const [selectedId, setSelectedId] = useState("");
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    void fetchMyTenants()
      .then((rows) => {
        setMemberships(rows);
        const stored = getDevTenantId();
        const initial =
          stored && rows.some((r) => r.tenantId === stored)
            ? stored
            : rows[0]?.tenantId ?? "";
        if (initial) {
          setSelectedId(initial);
          setDevTenantId(initial);
          onTenantSelected?.(initial);
        }
      })
      .catch((error: unknown) => {
        setMemberships([]);
        setLoadError(
          error instanceof Error ? error.message : "Could not load memberships",
        );
      });
    // Initial load only; parent supplies stable callback via ref pattern if needed.
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  if (loadError) {
    return (
      <p className="text-xs text-slate-500">
        Membership list unavailable ({loadError}). Enter tenant UUID manually
        below.
      </p>
    );
  }

  if (memberships.length === 0) {
    return null;
  }

  return (
    <MembershipSelect
      memberships={memberships}
      selectedId={selectedId}
      onChange={(tenantId) => {
        setSelectedId(tenantId);
        setDevTenantId(tenantId);
        onTenantSelected?.(tenantId);
      }}
    />
  );
}

type SelectProps = {
  memberships: MyTenantMembership[];
  selectedId: string;
  onChange: (tenantId: string) => void;
};

function MembershipSelect({ memberships, selectedId, onChange }: SelectProps) {
  return (
    <label className="block text-sm">
      <span className="font-medium text-slate-800">Your tenants</span>
      <select
        className="mt-1 w-full rounded-md border border-slate-300 px-3 py-2 text-sm"
        value={selectedId}
        onChange={(event) => onChange(event.target.value)}
      >
        {memberships.map((row) => (
          <option key={row.tenantId} value={row.tenantId}>
            {row.tenantName} ({row.tenantCode})
          </option>
        ))}
      </select>
    </label>
  );
}