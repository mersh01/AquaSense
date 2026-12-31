"use client";

import {
  ConfirmationDialog,
  DataTable,
  DetailDrawer,
  DynamicForm,
  ErrorAlert,
  LoadingState,
  PageHeader,
  StatisticsCard,
  StatusBadge,
  SuccessBanner,
  type DynamicFieldConfig,
} from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { listConnections } from "@/lib/api/connections";
import { listCustomers } from "@/lib/api/customers";
import { listDevices } from "@/lib/api/devices";
import { listInvoices } from "@/lib/api/billing";
import { listWorkOrders } from "@/lib/api/maintenance";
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
  type RoleScope,
  type RoleSummary,
  type UserRoleAssignment,
} from "@/lib/api/roles";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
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

export default function RolesAndUsersPage() {
  return (
    <TenantAccess permission={Permission.roleRead}>
      {(tenantId) => <RoleAdministration tenantId={tenantId} />}
    </TenantAccess>
  );
}

function RoleAdministration({ tenantId }: { tenantId: string }) {
  const { can, isFallback } = useTenantPermissions(tenantId);
  const queryClient = useQueryClient();

  const [createOpen, setCreateOpen] = useState(false);
  const [assignOpen, setAssignOpen] = useState(false);
  const [scope, setScope] = useState<RoleScope>("TENANT");
  const [resourceType, setResourceType] = useState("CUSTOMER");
  const [editingRole, setEditingRole] = useState<RoleSummary | null>(null);
  const [draft, setDraft] = useState<string[] | null>(null);
  const [revokeTarget, setRevokeTarget] = useState<UserRoleAssignment | null>(null);
  const [feedback, setFeedback] = useState<string | null>(null);

  const canManage = !isFallback && can(Permission.roleManage);
  const canReadUnits = !isFallback && can(Permission.organizationRead);
  const unitScope = scope === "ORGANIZATION_UNIT" || scope === "SUBTREE";
  const resourceScope = scope === "ASSIGNED_RESOURCE";
  const assignRoleSchema = z.object({
    userId: z.string().min(1, "Select a user"),
    roleId: z.string().min(1, "Select a role"),
    organizationUnitId: z.string().optional(),
    resourceType: z.string().trim().optional(),
    resourceId: z.string().trim().optional(),
    validUntil: z.string().optional().refine((value) => !value || Date.parse(value) > Date.now(), "Select a future expiry"),
  }).superRefine((values, ctx) => {
    if (unitScope && (!canReadUnits || !values.organizationUnitId)) {
      ctx.addIssue({ code: "custom", path: ["organizationUnitId"], message: "Select an organization unit" });
    }
    if (resourceScope) {
      if (!values.resourceType) {
        ctx.addIssue({ code: "custom", path: ["resourceType"], message: "Select a resource type" });
      }
      if (!values.resourceId) {
        ctx.addIssue({ code: "custom", path: ["resourceId"], message: "Select a resource" });
      }
    }
  });

  const rolesQuery = useQuery({
    queryKey: ["roles", tenantId],
    queryFn: () => listRoles(tenantId),
    retry: false,
  });

  const catalogQuery = useQuery({
    queryKey: ["permission-catalog", tenantId],
    queryFn: () => listPermissionCatalog(tenantId),
    retry: false,
  });

  const codesQuery = useQuery({
    queryKey: ["role-permissions", tenantId, editingRole?.id],
    queryFn: () => listRolePermissions(tenantId, editingRole!.id),
    enabled: Boolean(editingRole),
    retry: false,
  });
  const selectedPermissions = draft ?? codesQuery.data ?? [];

  const membersQuery = useQuery({
    queryKey: ["tenant-members", tenantId],
    queryFn: () => listTenantMembers(tenantId),
    retry: false,
  });

  const assignmentsQuery = useQuery({
    queryKey: ["user-roles", tenantId],
    queryFn: () => listUserRoleAssignments(tenantId),
    retry: false,
  });

  const orgUnitsQuery = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: canReadUnits && ((assignOpen && unitScope) || Boolean(assignmentsQuery.data?.some((row) => row.organizationUnitId))),
    retry: false,
  });
  const [resourceSearch, setResourceSearch] = useState("");
  const resourceCustomers = useQuery({
    queryKey: ["customers", tenantId, "role-resource", resourceSearch],
    queryFn: () => listCustomers(tenantId, 0, 50, resourceSearch),
    enabled: assignOpen && resourceScope && resourceType === "CUSTOMER" && can(Permission.customerRead),
  });
  const resourceConnections = useQuery({
    queryKey: ["connections", tenantId, "role-resource", resourceSearch],
    queryFn: () => listConnections(tenantId, 0, 50, { q: resourceSearch }),
    enabled: assignOpen && resourceScope && resourceType === "SERVICE_CONNECTION" && can(Permission.connectionRead),
  });
  const resourceDevices = useQuery({
    queryKey: ["devices", tenantId, "role-resource", resourceSearch],
    queryFn: () => listDevices(tenantId, 0, 50, resourceSearch),
    enabled: assignOpen && resourceScope && resourceType === "DEVICE" && can(Permission.deviceRead),
  });
  const resourceInvoices = useQuery({
    queryKey: ["finance", tenantId, "role-resource", resourceSearch],
    queryFn: () => listInvoices(tenantId, { size: 50, q: resourceSearch }),
    enabled: assignOpen && resourceScope && resourceType === "INVOICE" && can(Permission.billingInvoiceRead),
  });
  const resourceWorkOrders = useQuery({
    queryKey: ["maintenance", tenantId, "role-resource", resourceSearch],
    queryFn: () => listWorkOrders(tenantId, 0, 50, resourceSearch),
    enabled: assignOpen && resourceScope && resourceType === "WORK_ORDER" && can(Permission.maintenanceWorkOrderRead),
  });
  const resourceQuery = resourceType === "CUSTOMER" ? resourceCustomers
    : resourceType === "SERVICE_CONNECTION" ? resourceConnections
      : resourceType === "DEVICE" ? resourceDevices
        : resourceType === "INVOICE" ? resourceInvoices
          : resourceWorkOrders;
  const resourceOptions = resourceType === "CUSTOMER"
    ? (resourceCustomers.data?.content ?? []).map((item) => ({ value: item.id, label: `${item.customerNumber} — ${item.fullName}` }))
    : resourceType === "SERVICE_CONNECTION"
      ? (resourceConnections.data?.content ?? []).map((item) => ({ value: item.id, label: item.connectionNumber }))
      : resourceType === "DEVICE"
        ? (resourceDevices.data?.content ?? []).map((item) => ({ value: item.id, label: item.serialNumber }))
        : resourceType === "INVOICE"
          ? (resourceInvoices.data?.content ?? []).map((item) => ({ value: item.id, label: item.invoiceNumber }))
          : (resourceWorkOrders.data?.content ?? []).map((item) => ({ value: item.id, label: item.number || item.notes || item.status }));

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
    mutationFn: (values: z.infer<typeof createRoleSchema>) => createRole(tenantId, values),
    onSuccess: async () => {
      setCreateOpen(false);
      setFeedback("Role created.");
      await queryClient.invalidateQueries({ queryKey: ["roles", tenantId] });
    },
  });

  const savePermissionsMutation = useMutation({
    mutationFn: ({ roleId, codes }: { roleId: string; codes: string[] }) =>
      replaceRolePermissions(tenantId, roleId, codes),
    onSuccess: async (_, { roleId, codes }) => {
      queryClient.setQueryData(["role-permissions", tenantId, roleId], codes);
      setEditingRole(null);
      setFeedback("Role permissions updated.");
      await queryClient.invalidateQueries({ queryKey: ["tenant-permissions", tenantId] });
    },
  });

  const assignRoleMutation = useMutation({
    mutationFn: (values: z.infer<typeof assignRoleSchema>) =>
      assignUserRole(tenantId, {
        userId: values.userId,
        roleId: values.roleId,
        accessScope: scope,
        organizationUnitId: unitScope ? values.organizationUnitId : null,
        ...(resourceScope && { resourceType, resourceId: values.resourceId }),
        validUntil: values.validUntil ? new Date(values.validUntil).toISOString() : null,
      }),
    onSuccess: async () => {
      setAssignOpen(false);
      setFeedback("Role assigned to user.");
      await refreshAssignments();
    },
  });

  const revokeMutation = useMutation({
    mutationFn: (assignmentId: string) => revokeUserRole(tenantId, assignmentId),
    onSuccess: async () => {
      setRevokeTarget(null);
      setFeedback("Role assignment revoked.");
      await refreshAssignments();
    },
  });

  function refreshAssignments() {
    return Promise.all(["user-roles", "tenant-permissions"].map((key) =>
      queryClient.invalidateQueries({ queryKey: [key, tenantId] })));
  }

  function openPermissionsDrawer(role: RoleSummary) {
    setFeedback(null);
    savePermissionsMutation.reset();
    setEditingRole(role);
    setDraft(null);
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
        if (!row.original.organizationUnitId) return row.original.accessScope === "TENANT" ? "Tenant-wide" : "—";
        const unit = canReadUnits && unitMap.get(row.original.organizationUnitId);
        return unit ? `${unit.code} — ${unit.name}` : "Unit unavailable";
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
            onClick={() => {
              revokeMutation.reset();
              setFeedback(null);
              setRevokeTarget(row.original);
            }}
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
      placeholder: "Select a member",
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
      placeholder: "Select a role",
      type: "searchable-select",
      options: roles.filter((r) => r.status === "ACTIVE").map((r) => ({
        value: r.id,
        label: r.name,
        description: r.code,
      })),
    },
  ];
  if (unitScope && canReadUnits) {
    assignRoleFields.push({
      name: "organizationUnitId",
      label: "Organization Unit",
      type: "searchable-select",
      colSpan: 2,
      placeholder: orgUnitsQuery.isLoading ? "Loading units…" : "Select a unit",
      disabled: !orgUnitsQuery.isSuccess,
      options: orgUnits.map((u) => ({
        value: u.id,
        label: `${u.code} — ${u.name}`,
        description: u.status,
      })),
    });
  }
  if (resourceScope) {
    assignRoleFields.push({
      name: "resourceId", label: "Resource", type: "searchable-select", colSpan: 2,
      placeholder: "Select a record", options: resourceOptions,
      onSearch: setResourceSearch, loading: resourceQuery.isFetching, error: resourceQuery.error?.message,
      emptyMessage: "No records match",
    });
  }
  assignRoleFields.push({ name: "validUntil", label: "Valid Until (optional)", type: "datetime", colSpan: 2 });

  const required = [rolesQuery, membersQuery, assignmentsQuery, catalogQuery];
  const failures = required.filter((query) => query.isError);
  if (failures.length) return <ErrorAlert message="Could not load role administration."
    onRetry={() => failures.forEach((query) => void query.refetch())} />;
  if (required.some((query) => !query.data)) return <LoadingState label="Loading roles and assignments…" />;

  return (
      <div className="space-y-6">
        <PageHeader title="Roles & User Access"
          description="Inspect permissions and manage scoped role assignments for this utility."
          actions={canManage ? (
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => {
                  setFeedback(null);
                  createRoleMutation.reset();
                  setCreateOpen(true);
                }}
                className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 bg-white px-3 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                <Plus className="h-4 w-4" />
                New Role
              </button>
              <button
                type="button"
                onClick={() => {
                  setFeedback(null);
                  assignRoleMutation.reset();
                  setScope("TENANT");
                  setAssignOpen(true);
                }}
                className="inline-flex items-center gap-1.5 rounded-md bg-sky-700 px-3 py-2 text-sm font-medium text-white hover:bg-sky-800"
              >
                <Users className="h-4 w-4" />
                Assign Role
              </button>
            </div>
          ) : null} />
        <SuccessBanner message={feedback} />
        {canReadUnits && !assignOpen && orgUnitsQuery.isError && <ErrorAlert message="Could not load organization units."
          onRetry={() => void orgUnitsQuery.refetch()} />}
        <div className="grid gap-4 sm:grid-cols-3">
          <StatisticsCard label="Configured Roles" value={roles.length} icon={<ShieldCheck className="h-4 w-4" />} />
          <StatisticsCard label="Active Members" value={members.length} icon={<Users className="h-4 w-4" />} tone="sky" />
          <StatisticsCard label="Permission Definitions" value={catalog.length} icon={<KeyRound className="h-4 w-4" />} />
        </div>

        <section className="space-y-2">
          <h2 className="text-lg font-semibold text-slate-900">Tenant Roles</h2>
          <DataTable data={roles} columns={roleColumns} searchPlaceholder="Search roles..." />
        </section>

        <section className="space-y-2">
          <h2 className="text-lg font-semibold text-slate-900">User Role Assignments</h2>
          <DataTable data={assignments} columns={assignmentColumns} searchPlaceholder="Search by user, role, or scope..." />
        </section>

        <DetailDrawer
          open={createOpen && canManage}
          title="Create Custom Role"
          subtitle="Permissions can be attached immediately after creation."
          onClose={() => !createRoleMutation.isPending && setCreateOpen(false)}
        >
          <DynamicForm
            schema={createRoleSchema}
            fields={createRoleFields}
            onSubmit={(values) => createRoleMutation.mutate(values)}
            busy={createRoleMutation.isPending}
            error={createRoleMutation.error?.message ?? null}
            submitLabel="Create Role"
          />
        </DetailDrawer>

        <DetailDrawer
          open={assignOpen && canManage}
          title="Assign Role to User"
          subtitle="Choose the narrowest scope needed."
          onClose={() => !assignRoleMutation.isPending && setAssignOpen(false)}
        >
          <label className="mb-4 block text-xs font-medium text-slate-700">
            Access Scope
            <select className="control mt-1 w-full" value={scope} disabled={assignRoleMutation.isPending}
              onChange={(event) => setScope(event.target.value as RoleScope)}>
              <option value="TENANT">Entire utility</option>
              {canReadUnits && <option value="SUBTREE">Unit and descendants</option>}
              {canReadUnits && <option value="ORGANIZATION_UNIT">Single organization unit</option>}
              <option value="ASSIGNED_RESOURCE">Assigned resource</option>
              <option value="SELF">Self</option>
            </select>
          </label>
          {resourceScope && (
            <label className="mb-4 block text-xs font-medium text-slate-700">
              Resource type
              <select className="control mt-1 w-full" value={resourceType}
                onChange={(event) => { setResourceType(event.target.value); setResourceSearch(""); }}>
                <option value="CUSTOMER">Customer</option>
                <option value="SERVICE_CONNECTION">Service connection</option>
                <option value="DEVICE">Device</option>
                <option value="INVOICE">Invoice</option>
                <option value="WORK_ORDER">Work order</option>
              </select>
            </label>
          )}
          {unitScope && orgUnitsQuery.isError && <ErrorAlert message="Could not load organization units."
            onRetry={() => void orgUnitsQuery.refetch()} />}
          <DynamicForm
            schema={assignRoleSchema}
            fields={assignRoleFields}
            defaultValues={{ userId: "", roleId: "", resourceType }}
            onSubmit={(values) => assignRoleMutation.mutate(values)}
            busy={assignRoleMutation.isPending}
            error={assignRoleMutation.error?.message ?? null}
            submitLabel="Assign Role"
          />
        </DetailDrawer>

        <DetailDrawer
          open={Boolean(editingRole)}
          title={editingRole ? `Permissions: ${editingRole.name}` : "Role Permissions"}
          subtitle={editingRole?.code}
          onClose={() => !savePermissionsMutation.isPending && setEditingRole(null)}
        >
          {codesQuery.isError ? <ErrorAlert message="Could not load role permissions."
            onRetry={() => void codesQuery.refetch()} />
          : !codesQuery.data || codesQuery.isFetching ? <LoadingState label="Loading permissions…" /> : (
          <div className="space-y-4">
            <ErrorAlert message={savePermissionsMutation.error?.message} />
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
                            disabled={!canManage || savePermissionsMutation.isPending || (!checked && !can(perm.code))}
                            checked={checked}
                            onChange={(e) => {
                              setDraft(
                                e.target.checked
                                  ? [...selectedPermissions, perm.code]
                                  : selectedPermissions.filter((c) => c !== perm.code),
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
                  disabled={savePermissionsMutation.isPending || !draft || selectedPermissions.length === 0}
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
          </div>)}
        </DetailDrawer>

        <ConfirmationDialog
          open={Boolean(revokeTarget) && canManage}
          title="Revoke Role Assignment"
          description="The user will immediately lose permissions granted by this assignment."
          confirmLabel="Revoke"
          destructive
          busy={revokeMutation.isPending}
          error={revokeMutation.error?.message}
          onCancel={() => setRevokeTarget(null)}
          onConfirm={() => {
            if (revokeTarget) revokeMutation.mutate(revokeTarget.id);
          }}
        />
      </div>
  );
}
