"use client";

import {
  ConfirmationDialog, DataTable, DetailDrawer, DynamicForm, EmptyState, ErrorAlert,
  LoadingState, OrganizationSelector, PageHeader, StatusBadge, SuccessBanner,
} from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import {
  createOrganizationLevel, createOrganizationUnit, listOrganizationLevels, listOrganizationUnits,
  moveOrganizationUnit, updateOrganizationUnit, type OrganizationLevel, type OrganizationUnit,
} from "@/lib/api/organization";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { Plus } from "lucide-react";
import { useState } from "react";
import { z } from "zod";

const levelSchema = z.object({
  name: z.string().trim().min(1, "Enter a level name").max(100),
  code: z.string().trim().min(1, "Enter a code").max(50),
});
const editSchema = z.object({
  name: z.string().trim().min(1, "Enter a unit name").max(200),
  description: z.string().optional(),
});
const unitSchema = editSchema.extend({
  code: z.string().trim().min(1, "Enter a code").max(100),
  parentId: z.string().optional(),
});

type Operation =
  | { type: "level" }
  | { type: "unit"; level: OrganizationLevel }
  | { type: "edit" | "move" | "status"; unit: OrganizationUnit }
  | { type: "confirmMove"; unit: OrganizationUnit; parent: OrganizationUnit };

export default function OrganizationAdminPage() {
  return (
    <TenantAccess permission={Permission.organizationRead}>
      {(tenantId) => <Hierarchy tenantId={tenantId} />}
    </TenantAccess>
  );
}

function Hierarchy({ tenantId }: { tenantId: string }) {
  const { can, isFallback } = useTenantPermissions(tenantId);
  const manage = !isFallback && can(Permission.organizationManage);
  const [operation, setOperation] = useState<Operation | null>(null);
  const [message, setMessage] = useState("");
  const client = useQueryClient();
  const levelsQuery = useQuery({
    queryKey: ["organization-levels", tenantId],
    queryFn: () => listOrganizationLevels(tenantId),
    retry: false,
  });
  const unitsQuery = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    retry: false,
  });
  const mutation = useMutation({
    mutationFn: (save: () => Promise<{ name: string }>) => save(),
    onSuccess: async (saved) => {
      setOperation(null);
      setMessage(`Saved ${saved.name}.`);
      await Promise.all(["organization-units", "organization-levels", "dashboard-indicators", "tenant-permissions"]
        .map((key) => client.invalidateQueries({ queryKey: [key, tenantId] })));
    },
  });
  function open(next: Operation | null) {
    if (mutation.isPending) return;
    mutation.reset();
    setMessage("");
    setOperation(next);
  }

  if (levelsQuery.isError || unitsQuery.isError) {
    return <ErrorAlert message="Could not load the hierarchy." onRetry={() => {
      void levelsQuery.refetch();
      void unitsQuery.refetch();
    }} />;
  }
  if (!levelsQuery.data || !unitsQuery.data) return <LoadingState label="Loading hierarchy…" />;

  const levels = [...levelsQuery.data].sort((a, b) => a.depth - b.depth);
  const units = unitsQuery.data;
  const previous = levels.at(-1);
  const byId = new Map(units.map((unit) => [unit.id, unit]));
  const byLevel = new Map(levels.map((level) => [level.id, level]));
  function parents(level: OrganizationLevel) {
    return units.filter((unit) => byLevel.get(unit.levelId)?.depth === level.depth - 1);
  }
  const columns: ColumnDef<OrganizationUnit>[] = [
    { accessorKey: "name", header: "Unit" },
    { accessorKey: "code", header: "Code" },
    { id: "level", header: "Level", accessorFn: (row) => byLevel.get(row.levelId)?.name ?? "—" },
    { id: "parent", header: "Parent unit", accessorFn: (row) =>
      row.parentId ? byId.get(row.parentId)?.name ?? "Outside your scope" : "Root" },
    { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
  ];
  if (manage) columns.push({
    id: "actions", header: "Actions", enableSorting: false,
    cell: ({ row: { original: unit } }) => (
      <div className="flex flex-wrap gap-x-3 text-xs font-medium text-sky-800">
        <button className="py-2 hover:underline" onClick={() => open({ type: "edit", unit })}>Edit</button>
        {unit.parentId && <button className="py-2 hover:underline" onClick={() => open({ type: "move", unit })}>Move</button>}
        <button className="py-2 hover:underline" onClick={() => open({ type: "status", unit })}>
          {unit.status === "ACTIVE" ? "Deactivate" : "Activate"}
        </button>
      </div>
    ),
  });

  const form = { busy: mutation.isPending, error: mutation.error?.message, columns: 1 as const };
  const action = manage ? operation : null;
  return (
    <div className="space-y-6">
      <PageHeader title="Organization" description="Levels define the hierarchy. Units represent the teams and service areas within it."
        actions={manage && <button className="control" onClick={() => open({ type: "level" })}><Plus size={16} />Add level</button>} />
      <SuccessBanner message={message} />
      {!manage && <p className="text-sm text-slate-600">You have read-only access to this hierarchy.</p>}
      {!levels.length ? <EmptyState title="No levels yet" description={manage ? "Add a root level to start your hierarchy." : undefined} /> : (
        <ol className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {levels.map((level) => (
            <li className="panel" key={level.id}>
              <p className="text-xs font-medium text-slate-500">Level {level.depth} · {level.code}</p>
              <h2 className="my-2 break-words text-lg font-semibold">{level.name}</h2>
              {manage && <button className="control" onClick={() => open({ type: "unit", level })}>
                <Plus size={15} />Add unit<span className="sr-only"> to {level.name}</span>
              </button>}
            </li>
          ))}
        </ol>
      )}
      <section className="space-y-3">
        <h2 className="text-lg font-semibold">Organization units ({units.length})</h2>
        <DataTable data={units} columns={columns} searchPlaceholder="Search units, codes or parents…" />
      </section>
      {action?.type === "level" && (
        <DetailDrawer open title="Add level" subtitle={previous ? `Below ${previous.name} · depth ${previous.depth + 1}` : "Root level · depth 1"} onClose={() => open(null)}>
          <DynamicForm {...form} schema={levelSchema} fields={[
            { name: "name", label: "Level name", type: "text" },
            { name: "code", label: "Code", type: "text" },
          ]} submitLabel="Create level" onSubmit={(values) => mutation.mutate(() => createOrganizationLevel(tenantId, {
            ...values, depth: (previous?.depth ?? 0) + 1, allowedParentLevelIds: previous ? [previous.id] : [],
          }))} />
        </DetailDrawer>
      )}
      {action?.type === "unit" && (
        <DetailDrawer open title="Add unit" subtitle={action.level.name} onClose={() => open(null)}>
          {action.level.depth > 1 && !parents(action.level).length
            ? <EmptyState title="No available parent units" description="A unit at the preceding level is required." />
            : <DynamicForm {...form} schema={action.level.depth > 1
                ? unitSchema.extend({ parentId: z.string().min(1, "Select a parent unit") }) : unitSchema}
                fields={[
                  { name: "name", label: "Unit name", type: "text" },
                  { name: "code", label: "Code", type: "text" },
                  ...(action.level.depth === 1 ? [] : [{
                    name: "parentId" as const, label: "Parent unit", type: "select" as const,
                    options: parents(action.level).map((p) => ({ value: p.id, label: `${p.name} (${p.code})` })),
                  }]),
                  { name: "description", label: "Description", type: "textarea" },
                ]} submitLabel="Create unit" onSubmit={(values) => mutation.mutate(() => createOrganizationUnit(tenantId, {
                  ...values, levelId: action.level.id, parentId: values.parentId || null,
                }))} />}
        </DetailDrawer>
      )}
      {action?.type === "edit" && (
        <DetailDrawer open title="Edit unit" subtitle={action.unit.code} onClose={() => open(null)}>
          <DynamicForm {...form} schema={editSchema} defaultValues={{ name: action.unit.name, description: action.unit.description ?? "" }}
            fields={[
              { name: "name", label: "Unit name", type: "text" },
              { name: "description", label: "Description", type: "textarea" },
            ]} onSubmit={({ name, description }) => mutation.mutate(() => updateOrganizationUnit(tenantId, action.unit.id, {
              name, description: description || null, status: action.unit.status,
            }))} />
        </DetailDrawer>
      )}
      {action?.type === "move" && (
        <DetailDrawer open title={`Move ${action.unit.name}`} onClose={() => open(null)}>
          <label className="text-sm font-medium">New parent unit
            <OrganizationSelector value={null} units={units.filter((p) => p.id !== action.unit.parentId &&
              byLevel.get(p.levelId)?.depth === (byLevel.get(action.unit.levelId)?.depth ?? 0) - 1)}
              onChange={(id) => {
                const parent = id && byId.get(id);
                if (parent) open({ type: "confirmMove", unit: action.unit, parent });
              }} />
          </label>
        </DetailDrawer>
      )}
      {action?.type === "confirmMove" && (
        <ConfirmationDialog open title="Move unit?" confirmLabel="Move unit" busy={form.busy} error={form.error}
          description={`Move ${action.unit.name} under ${action.parent.name} (${action.parent.code})? This can change access to its subtree.`}
          onCancel={() => open(null)}
          onConfirm={() => mutation.mutate(() => moveOrganizationUnit(tenantId, action.unit.id, action.parent.id))} />
      )}
      {action?.type === "status" && (
        <ConfirmationDialog open title={action.unit.status === "ACTIVE" ? "Deactivate unit?" : "Activate unit?"}
          description={`${action.unit.name} (${action.unit.code}) will become ${action.unit.status === "ACTIVE" ? "inactive" : "active"}.`}
          destructive={action.unit.status === "ACTIVE"} busy={form.busy} error={form.error} onCancel={() => open(null)}
          onConfirm={() => mutation.mutate(() => updateOrganizationUnit(tenantId, action.unit.id, {
            name: action.unit.name, description: action.unit.description,
            status: action.unit.status === "ACTIVE" ? "INACTIVE" : "ACTIVE",
          }))} />
      )}
    </div>
  );
}
