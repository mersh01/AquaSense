"use client";

import { DataTable, DynamicForm, ErrorAlert, LoadingState, StatusBadge } from "@/components/shared";
import {
  createTariffPlan, createTariffPlanVersion, getTariffPlan,
  type TariffPlanSummary, type TariffRuleSummary,
} from "@/lib/api/billing";
import { useQuery } from "@tanstack/react-query";
import { useState, type ReactNode } from "react";
import { z } from "zod";
import { isPositive, tariffDecimal } from "./decimal";
import { useFinancialAction } from "./financial-action";

type Props = {
  tenantId: string;
  plans: TariffPlanSummary[];
  canRead: boolean;
  canManage: boolean;
  loading: boolean;
  more: ReactNode;
};

export function TariffPlans({ tenantId, plans, canRead, canManage, loading, more }: Props) {
  const [viewId, setViewId] = useState("");
  const detail = useQuery({
    queryKey: ["finance", tenantId, "tariff", viewId],
    queryFn: () => getTariffPlan(tenantId, viewId),
    enabled: canRead && Boolean(viewId),
  });
  return (
    <section className="panel space-y-4">
      <h2 className="font-semibold">Tariff plans</h2>
      {canRead && <>
        <DataTable data={plans} loading={loading} searchPlaceholder="Search loaded plans" toolbarExtra={more}
          emptyMessage="No tariff plans found." columns={[
            { accessorKey: "code", header: "Code" },
            { accessorKey: "name", header: "Name" },
            { accessorKey: "customerClass", header: "Customer class" },
            { accessorKey: "effectiveFrom", header: "Effective from" },
            { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
            { id: "rules", header: "Rules", cell: ({ row }) =>
              <button className="text-sky-800 hover:underline" onClick={() => setViewId(row.original.id)}>View rules</button> },
          ]} />
        {detail.isLoading && <LoadingState label="Loading tariff rules…" />}
        <ErrorAlert message={detail.error?.message} onRetry={() => void detail.refetch()} />
        {detail.data && <div className="space-y-2">
          <h3 className="text-sm font-medium">{detail.data.plan.code} · {detail.data.plan.name}</h3>
          <DataTable<TariffRuleSummary> data={detail.data.rules} searchable={false} columns={[
            { accessorKey: "calculationType", header: "Type" },
            { accessorKey: "minimumUsage", header: "Min m³", enableSorting: false },
            { accessorKey: "maximumUsage", header: "Max m³", enableSorting: false, cell: ({ row }) => row.original.maximumUsage ?? "∞" },
            { accessorKey: "unitPrice", header: "Unit price", enableSorting: false },
            { accessorKey: "fixedCharge", header: "Fixed charge", enableSorting: false },
          ]} />
        </div>}
      </>}
      {canManage && <TariffEditor tenantId={tenantId} plans={plans.filter((p) => p.status === "ACTIVE")} />}
    </section>
  );
}

function TariffEditor({ tenantId, plans }: Pick<Props, "tenantId" | "plans">) {
  const [sourceId, setSourceId] = useState("");
  const [tiered, setTiered] = useState(false);
  const source = plans.find((plan) => plan.id === sourceId);
  const action = useFinancialAction(tenantId);
  const schema = z.object({
    name: source ? z.string().trim().max(150).optional() : z.string().trim().min(1).max(150),
    code: source ? z.string().optional() : z.string().trim().min(1).max(100),
    customerClass: z.string().trim().max(50).optional(),
    effectiveFrom: z.iso.date(),
    fixedCharge: tariffDecimal,
    unitPrice: tariffDecimal,
    threshold: tiered ? tariffDecimal.refine(isPositive, "Threshold must be positive.") : z.string().optional(),
    upperPrice: tiered ? tariffDecimal : z.string().optional(),
  });
  return (
    <div className="space-y-3 border-t pt-4">
      <h3 className="font-semibold">Create tariff or version</h3>
      {action.feedback}
      <div className="flex flex-wrap gap-3 text-sm">
        <label className="min-w-0 flex-1">Source plan
          <select className="control mt-1 w-full" value={source?.id ?? ""} onChange={(event) => setSourceId(event.target.value)}>
            <option value="">New tariff code</option>
            {plans.map((plan) => <option key={plan.id} value={plan.id}>{plan.code} · {plan.name}</option>)}
          </select>
        </label>
        <label>Pricing
          <select className="control mt-1 block" value={tiered ? "tiered" : "linear"} onChange={(event) => setTiered(event.target.value === "tiered")}>
            <option value="linear">Linear</option>
            <option value="tiered">Tiered · two blocks</option>
          </select>
        </label>
      </div>
      <DynamicForm key={`${source?.id}-${tiered}-${action.revision}`} schema={schema}
        defaultValues={{ fixedCharge: "0", name: source?.name ?? "" }} busy={action.busy}
        fields={[
          { name: "name", label: "Tariff name", type: "text" },
          ...(!source ? [
            { name: "code", label: "Code", type: "text" },
            { name: "customerClass", label: "Customer class (optional)", type: "text" },
          ] as const : []),
          { name: "effectiveFrom", label: "Effective from (UTC date)", type: "date" },
          { name: "fixedCharge", label: "Fixed charge", type: "text" },
          { name: "unitPrice", label: tiered ? "First block unit price" : "Unit price", type: "text" },
          ...(tiered ? [
            { name: "threshold", label: "First block maximum (m³)", type: "text" },
            { name: "upperPrice", label: "Unit price above maximum", type: "text" },
          ] as const : []),
        ]} submitLabel={source ? "Create version" : "Create tariff"} onSubmit={(values) => {
          const { threshold, upperPrice, unitPrice, name, fixedCharge } = values;
          const pricing = threshold && upperPrice ? { tiers: [
            { minimumUsage: "0", maximumUsage: threshold, unitPrice },
            { minimumUsage: threshold, unitPrice: upperPrice },
          ] } : { unitPrice };
          const input = { effectiveFrom: `${values.effectiveFrom}T00:00:00Z`, fixedCharge, ...pricing };
          action.confirm({
            title: source ? "Create successor tariff?" : "Create tariff?",
            description: `${source?.code ?? values.code} from ${values.effectiveFrom} UTC. Fixed ${fixedCharge}, unit price ${unitPrice}${tiered ? ` then ${upperPrice} above ${threshold} m³` : ""}.${source ? " This deactivates the previous plan." : ""}`,
            execute: async () => {
              const plan = source
                ? await createTariffPlanVersion(tenantId, source.id, { ...input, name: name || undefined })
                : await createTariffPlan(tenantId, { ...input, name: name!, code: values.code!, customerClass: values.customerClass || undefined });
              setSourceId("");
              return `Created ${plan.code} · ${plan.name}.`;
            },
          });
        }} />
    </div>
  );
}
