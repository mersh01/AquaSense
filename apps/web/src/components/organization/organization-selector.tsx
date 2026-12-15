"use client";

import type { OrganizationUnit } from "@/lib/api/organization";

type OrganizationSelectorProps = {
  units: OrganizationUnit[];
  value: string | null;
  onChange: (unitId: string | null) => void;
  disabled?: boolean;
  allowEmpty?: boolean;
  emptyLabel?: string;
  id?: string;
};

export function OrganizationSelector({
  units,
  value,
  onChange,
  disabled = false,
  allowEmpty = true,
  emptyLabel = "— Select unit —",
  id = "organization-unit",
}: OrganizationSelectorProps) {
  return (
    <select
      id={id}
      className="w-full rounded-md border border-slate-300 bg-white px-3 py-2 text-sm shadow-sm focus:border-sky-500 focus:outline-none focus:ring-1 focus:ring-sky-500 disabled:bg-slate-100"
      value={value ?? ""}
      disabled={disabled}
      onChange={(event) => {
        const next = event.target.value;
        onChange(next === "" ? null : next);
      }}
    >
      {allowEmpty ? <option value="">{emptyLabel}</option> : null}
      {units.map((unit) => (
        <option key={unit.id} value={unit.id}>
          {unit.code} — {unit.name} ({unit.status})
        </option>
      ))}
    </select>
  );
}