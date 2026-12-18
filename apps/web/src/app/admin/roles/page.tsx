"use client";

import { AppShell } from "@/components/layout/app-shell";
import {
  ConfirmationDialog,
  DataTable,
  DetailDrawer,
  DynamicForm,
  StatisticsCard,
  StatusBadge,
  type DynamicFieldConfig,
} from "@/components/shared";
import { listOrganizationUnits } from "@/lib/api/organization";
import {
  assignUserRole,
  createRole,
  listPermissionCatalog,
  listRolePermissions,
  listRoles,
  listTenantMembers,
  listUserRoleAssignments,
  replaceRolePermissions,
  revokeUserRole,
  type PermissionDefinition,
  type RoleSummary,
  type UserRoleAssignment,
} from "@/lib/api/roles";
import { useActiveTenantId, useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { KeyRound, Plus, ShieldCheck, Trash2, Users } from "lucide-react";
import { useMemo, useState } from "react";
import { z } from "zod";

const createRoleSchema = z.object({
  name: z.string().trim().min(2, "Role name is required").max(100),
  code: z
    .string()
    .trim()
    .min(2, "Role code is required")
    .max(100)
    .regex(/^[A-Za-z0-9_.-]+$/, "Use letters, numbers, underscores, dots, or hyphens"),
  description: z.string().max(500).optional(),
});

const assignRoleSchema = z.object({
  userId: z.string().min(1, "Select a user"),
  roleId: z.string().min(1, "Select a role"),
  accessScope: z.enum(["TENANT", "ORGANIZATION", "SUBTREE", "ASSIGNED_RESOURCES", "SELF"]),
  organizationUnitId: z.string().optional(),
  validUntil: z.string().optional(),
});

export default function RolesAndUsersPage() {
  const tenantId = useActiveTenantId();
  const { can } = useTenantPermissions(tenantId);
  const queryClient = useQueryClient();

  const [createOpen, setCreateOpen] = useState(false);
  const [assignOpen, setAssignOpen] = useState(false);
  const [editingRole, setEditingRole] = useState<RoleSummary | null>(null);
  const [selectedPermissions, setSelectedPermissions] = useState<string[]>([]);
  const [revokeTarget, setRevokeTarget] = useState<UserRoleAssignment | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const canManage = can(Permission.roleManage);

  const rolesQuery = useQuery({
    queryKey: ["roles", tenantId],
    queryFn: () => listRoles(tenantId!),
    enabled: Boolean(tenantId),
  });

  const catalogQuery = useQuery({
    queryKey: ["permission-catalog", tenantId],
    queryFn: () => listPermissionCatalog(tenantId!),
    enabled: Boolean(tenantId),
  });

  const membersQuery = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId!),
    enabled: Boolean(tenantId),
  });

  const assignmentsQuery = useQuery({
    queryKey: ["user-roles", tenantId],
    queryFn: () => listUserRoleAssignments(tenantId!),
    enabled: Boolean(tenantId),
  });

  const orgUnitsQuery = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId!),
    enabled: Boolean(tenantId),
  });

  const roles = useMemo(() => rolesQuery.data ?? [], [rolesQuery.data]);
  const catalog = useMemo(() => catalogQuery.data ?? [], [catalogQuery.data]);
  const members = useMemo(() => membersQuery.data ?? [], [membersQuery.data]);
  const assignments = useMemo(() => assignmentsQuery.data ?? [], [assignmentsQuery.data]);
  const orgUnits = useMemo(() => orgUnitsQuery.data ?? [], [orgUnitsQuery.data]);

  const roleMap = useMemo(() => new Map(roles.map((r) => [r.id, r])), [roles]);
  const memberMap = useMemo(() => new Map(members.map((m) => [m.id, m])), [members]);
  const unitMap = useMemo(() => new Map(orgUnits.map((u) => [u.id, u])), [orgUnits]);

  const groupedCatalog = useMemo(() => {
    const groups = new Map<string, PermissionDefinition[]>();
    for (const perm of catalog) {
      const list = groups.get(perm.module) ?? [];
      list.push(perm);
      groups.set(perm.module, list);
    }
    return Array.from(groups.entries()).sort(([a], [b]) => a.localeCompare(b));
  }, [catalog]);

  const createRoleMutation = useMutation({
    mutationFn: (values: z.infer<typeof createRoleSchema>) => createRole(tenantId!, values),
    onSuccess: async () => {
      setCreateOpen(false);
      setFeedback("Role created.");
      await queryClient.invalidateQueries({ queryKey: ["roles", tenantId] });
    },
  });

  const savePermissionsMutation = useMutation({
    mutationFn: ({ roleId, codes }: { roleId: string; codes: string[] }) =>
      replaceRolePermissions(tenantId!, roleId, codes),
    onSuccess: async () => {
      setEditingRole(null);
      setFeedback("Role permissions updated.");
      await queryClient.invalidateQueries({ queryKey: ["tenant-permissions", tenantId] });
    },
  });

  const assignRoleMutation = useMutation({
    mutationFn: (values: z.infer<typeof assignRoleSchema>) =>
      assignUserRole(tenantId!, {
        userId: values.userId,
        roleId: values.roleId,
        accessScope: values.accessScope,
        organizationUnitId: values.organizationUnitId || null,
        validUntil: values.validUntil ? new Date(values.validUntil).toISOString() : null,
      }),
    onSuccess: async () => {
      setAssignOpen(false);
      setFeedback("Role assigned to user.");
      await queryClient.invalidateQueries({ queryKey: ["user-roles", tenantId] });
    },
  });

  const revokeMutation = useMutation({
    mutationFn: (assignmentId: string) => revokeUserRole(tenantId!, assignmentId),
    onSuccess: async () => {
      setRevokeTarget(null);
      setFeedback("Role assignment revoked.");
      await queryClient.invalidateQueries({ queryKey: ["user-roles", tenantId] });
    },
  });

  async function openPermissionsDrawer(role: RoleSummary) {
    setEditingRole(role);
    setSelectedPermissions([]);
    if (!tenantId) return;
    try {
      const codes = await listRolePermissions(tenantId, role.id);
      setSelectedPermissions(codes);
    } catch (err) {
      setFeedback(err instanceof Error ? err.message : "Failed to load role permissions");
    }
  }

  const roleColumns: ColumnDef<RoleSummary, unknown>[] = [
    { accessorKey: "name", header: "Role" },
    {
      accessorKey: "code",
      header: "Code",
      cell: ({ row }) => <span className="font-mono text-xs">{row.original.code}</span>,
    },
    {
      accessorKey: "description",
      header: "Description",
      cell: ({ row }) => (
        <span className="text-xs text-slate-600">{row.original.description ?? "—"}</span>
      ),
    },
    {
      accessorKey: "status",
      header: "Status",
      cell: ({ row }) => <StatusBadge status={row.original.status} />,
    },
    {
      id: "actions",
      header: "Permissions",
      enableSorting: false,
      cell: ({ row }) => (
        <button
          type="button"
          onClick={() => void openPermissionsDrawer(row.original)}
          className="inline-flex items-center gap-1 text-xs font-medium text-sky-700 hover:underline"
        >
          <KeyRound className="h-3.5 w-3.5" />
          {canManage ? "Manage" : "View"}
        </button>
      ),
    },
  ];

  const assignmentColumns: ColumnDef<UserRoleAssignment, unknown>[] = [
    {
      id: "user",
      header: "User",
      accessorFn: (row) => {
        const m = memberMap.get(row.userId);
        return m ? `${m.fullName ?? ""} ${m.email ?? ""}`.trim() || row.userId : row.userId;
      },
      cell: ({ row }) => {
        const m = memberMap.get(row.original.userId);
        return (
          <div>
            <p className="font-medium text-slate-900">{m?.fullName ?? row.original.userId}</p>
            {m?.email ? <p className="text-xs text-slate-500">{m.email}</p> : null}
          </div>
        );
      },
    },
    {
      id: "role",
      header: "Role",
      accessorFn: (row) => roleMap.get(row.roleId)?.name ?? row.roleId,
      cell: ({ row }) => {
        const r = roleMap.get(row.original.roleId);
        return (
          <div>
            <p className="font-medium text-slate-900">{r?.name ?? row.original.roleId}</p>
            {r ? <p className="font-mono text-[11px] text-slate-500">{r.code}</p> : null}
          </div>
        );
      },
    },
    {
      accessorKey: "accessScope",
      header: "Scope",
      cell: ({ row }) => <StatusBadge status={row.original.accessScope} tone="sky" />,
    },
    {
      id: "orgUnit",
      header: "Organization Unit",
      cell: ({ row }) => {
        const unit = row.original.organizationUnitId
          ? unitMap.get(row.original.organizationUnitId)
          : null;
        return unit ? `${unit.code} — ${unit.name}` : "Tenant-wide";
      },
    },
    {
      accessorKey: "validUntil",
      header: "Expires",
      cell: ({ row }) => (
        <span className="text-xs text-slate-600">
          {row.original.validUntil ? formatDateTime(row.original.validUntil) : "No expiry"}
        </span>
      ),
    },
    {
      id: "actions",
      header: "",
      enableSorting: false,
      cell: ({ row }) =>
        canManage ? (
          <button
            type="button"
            onClick={() => setRevokeTarget(row.original)}
            className="inline-flex items-center gap-1 text-xs font-medium text-rose-700 hover:underline"
          >
            <Trash2 className="h-3.5 w-3.5" />
            Revoke
          </button>
        ) : null,
    },
  ];

  const createRoleFields: DynamicFieldConfig<keyof z.infer<typeof createRoleSchema>>[] = [
    { name: "name", label: "Role name", type: "text", placeholder: "e.g. Regional Billing Lead" },
    { name: "code", label: "Role code", type: "text", placeholder: "e.g. REGIONAL_BILLING_LEAD" },
    {
      name: "description",
      label: "Description",
      type: "textarea",
      colSpan: 2,
      placeholder: "Describe responsibilities for this role",
    },
  ];

  const assignRoleFields: DynamicFieldConfig<keyof z.infer<typeof assignRoleSchema>>[] = [
    {
      name: "userId",
      label: "Tenant Member",
      type: "searchable-select",
      colSpan: 2,
      options: members.map((m) => ({
        value: m.id,
        label: m.fullName || m.email || m.id,
        description: m.email ?? m.id,
      })),
    },
    {
      name: "roleId",
      label: "Role",
      type: "searchable-select",
      options: roles.map((r) => ({
        value: r.id,
        label: r.name,
        description: r.code,
      })),
    },
    {
      name: "accessScope",
      label: "Access Scope",
      type: "select",
      options: [
        { value: "TENANT", label: "TENANT (Entire utility)" },
        { value: "SUBTREE", label: "SUBTREE (Unit + descendants)" },
        { value: "ORGANIZATION", label: "ORGANIZATION (Single unit)" },
        { value: "ASSIGNED_RESOURCES", label: "ASSIGNED_RESOURCES" },
        { value: "SELF", label: "SELF" },
      ],
    },
    {
      name: "organizationUnitId",
      label: "Organization Unit (for ORGANIZATION / SUBTREE)",
      type: "searchable-select",
      colSpan: 2,
      options: orgUnits.map((u) => ({
        value: u.id,
        label: `${u.code} — ${u.name}`,
        description: u.status,
      })),
    },
    {
      name: "validUntil",
      label: "Valid Until (optional)",
      type: "datetime",
      colSpan: 2,
    },
  ];

  return (
    <AppShell>
      <div className="space-y-6">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <div>
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900">
              Roles &amp; User Access
            </h1>
            <p className="text-sm text-slate-600">
              Configure dynamic RBAC/ABAC roles, inspect the permission catalog, and manage scoped
              user assignments.
            </p>
          </div>
          {tenantId && canManage ? (
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setCreateOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                <Plus className="h-4 w-4" />
                New Role
              </button>
              <button
                type="button"
                onClick={() => setAssignOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-md bg-sky-700 px-3 py-2 text-sm font-medium text-white hover:bg-sky-800"
              >
                <Users className="h-4 w-4" />
                Assign Role
              </button>
            </div>
          ) : null}
        </div>

        {!tenantId ? (
          <p className="rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-800">
            Select a tenant in the header to manage roles and user assignments.
          </p>
        ) : null}

        {feedback ? (
          <p className="rounded-md border border-sky-200 bg-sky-50 px-4 py-2 text-sm text-sky-900">
            {feedback}
          </p>
        ) : null}

        {tenantId ? (
          <>
            <div className="grid gap-4 sm:grid-cols-3">
              <StatisticsCard
                label="Configured Roles"
                value={roles.length}
                icon={<ShieldCheck className="h-4 w-4" />}
              />
              <StatisticsCard
                label="Active Members"
                value={members.length}
                icon={<Users className="h-4 w-4" />}
                tone="sky"
              />
              <StatisticsCard
                label="Permission Definitions"
                value={catalog.length}
                icon={<KeyRound className="h-4 w-4" />}
              />
            </div>

            <section className="space-y-2">
              <h2 className="text-lg font-semibold text-slate-900">Tenant Roles</h2>
              <DataTable
                data={roles}
                columns={roleColumns}
                loading={rolesQuery.isLoading}
                searchPlaceholder="Search roles..."
              />
            </section>

            <section className="space-y-2">
              <h2 className="text-lg font-semibold text-slate-900">User Role Assignments</h2>
              <DataTable
                data={assignments}
                columns={assignmentColumns}
                loading={assignmentsQuery.isLoading}
                searchPlaceholder="Search by user, role, or scope..."
              />
            </section>
          </>
        ) : null}

        <DetailDrawer
          open={createOpen}
          title="Create Custom Role"
          subtitle="Permissions can be attached immediately after creation."
          onClose={() => setCreateOpen(false)}
        >
          <DynamicForm
            schema={createRoleSchema}
            fields={createRoleFields}
            onSubmit={async (values) => {
              await createRoleMutation.mutateAsync(values);
            }}
            busy={createRoleMutation.isPending}
            error={createRoleMutation.error?.message ?? null}
            submitLabel="Create Role"
          />
        </DetailDrawer>

        <DetailDrawer
          open={assignOpen}
          title="Assign Role to User"
          subtitle="Scope controls tenant, subtree, or single-unit access."
          onClose={() => setAssignOpen(false)}
        >
          <DynamicForm
            schema={assignRoleSchema}
            fields={assignRoleFields}
            defaultValues={{ accessScope: "TENANT" }}
            onSubmit={async (values) => {
              await assignRoleMutation.mutateAsync(values);
            }}
            busy={assignRoleMutation.isPending}
            error={assignRoleMutation.error?.message ?? null}
            submitLabel="Assign Role"
          />
        </DetailDrawer>

        <DetailDrawer
          open={Boolean(editingRole)}
          title={editingRole ? `Permissions: ${editingRole.name}` : "Role Permissions"}
          subtitle={editingRole?.code}
          onClose={() => setEditingRole(null)}
        >
          <div className="space-y-4">
            <p className="text-xs text-slate-500">
              {selectedPermissions.length} permission(s) selected.
            </p>
            <div className="space-y-4">
              {groupedCatalog.map(([moduleName, perms]) => (
                <div key={moduleName} className="rounded-md border border-slate-200 p-3">
                  <p className="text-xs font-semibold uppercase tracking-wide text-slate-700">
                    {moduleName}
                  </p>
                  <div className="mt-2 space-y-1.5">
                    {perms.map((perm) => {
                      const checked = selectedPermissions.includes(perm.code);
                      return (
                        <label
                          key={perm.code}
                          className="flex items-start gap-2 text-xs text-slate-700"
                        >
                          <input
                            type="checkbox"
                            disabled={!canManage}
                            checked={checked}
                            onChange={(e) => {
                              setSelectedPermissions((prev) =>
                                e.target.checked
                                  ? [...prev, perm.code]
                                  : prev.filter((c) => c !== perm.code),
                              );
                            }}
                            className="mt-0.5 rounded border-slate-300 text-sky-700"
                          />
                          <span>
                            <span className="font-mono font-medium text-slate-900">
                              {perm.code}
                            </span>
                            {perm.description ? (
                              <span className="block text-slate-500">{perm.description}</span>
                            ) : null}
                          </span>
                        </label>
                      );
                    })}
                  </div>
                </div>
              ))}
            </div>
            {canManage && editingRole ? (
              <div className="flex justify-end gap-2 border-t border-slate-200 pt-3">
                <button
                  type="button"
                  disabled={savePermissionsMutation.isPending || selectedPermissions.length === 0}
                  onClick={() =>
                    savePermissionsMutation.mutate({
                      roleId: editingRole.id,
                      codes: selectedPermissions,
                    })
                  }
                  className="rounded-md bg-sky-700 px-4 py-2 text-sm font-medium text-white hover:bg-sky-800 disabled:opacity-50"
                >
                  {savePermissionsMutation.isPending ? "Saving..." : "Save Permissions"}
                </button>
              </div>
            ) : null}
          </div>
        </DetailDrawer>

        <ConfirmationDialog
          open={Boolean(revokeTarget)}
          title="Revoke Role Assignment"
          description="The user will immediately lose permissions granted by this assignment."
          confirmLabel="Revoke"
          destructive
          busy={revokeMutation.isPending}
          onCancel={() => setRevokeTarget(null)}
          onConfirm={() => {
            if (revokeTarget) revokeMutation.mutate(revokeTarget.id);
          }}
        />
      </div>
    </AppShell>
  );
}
