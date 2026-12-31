"use client";

import { listCustomers } from "@/lib/api/customers";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { SearchableSelect } from "./searchable-select";

export function CustomerSelect({
  tenantId,
  value,
  onChange,
  excludeId,
  disabled,
  label = "Customer",
}: {
  tenantId: string;
  value: string;
  onChange: (id: string) => void;
  excludeId?: string;
  disabled?: boolean;
  label?: string;
}) {
  const [search, setSearch] = useState("");
  const customers = useQuery({
    queryKey: ["customers", tenantId, "picker", search],
    queryFn: () => listCustomers(tenantId, 0, 50, search),
  });
  const options = (customers.data?.content ?? [])
    .filter((item) => item.id !== excludeId)
    .map((item) => ({
      value: item.id,
      label: `${item.customerNumber} — ${item.fullName}`,
      description: item.phone ?? item.status,
    }));
  return (
    <div className="space-y-1 text-sm">
      <span>{label}</span>
      <SearchableSelect
        value={value || null}
        disabled={disabled}
        placeholder="Select a customer"
        searchPlaceholder={`Search ${label.toLowerCase()}`}
        options={options}
        onSearch={setSearch}
        loading={customers.isFetching}
        error={customers.error?.message}
        emptyMessage="No customers match"
        onChange={(id) => onChange(id ?? "")}
      />
    </div>
  );
}
