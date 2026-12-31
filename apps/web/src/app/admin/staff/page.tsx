"use client";

import {
  DataTable, DynamicForm, ErrorAlert, PageHeader, StatusBadge, SuccessBanner, type DynamicFieldConfig,
} from "@/components/shared";
import { TenantAccess } from "@/components/shared/tenant-access";
import { listOrganizationUnits } from "@/lib/api/organization";
import { listRoles } from "@/lib/api/roles";
import {
  createStaffInvitation, listStaffInvitations, resendStaffInvitation, revokeStaffInvitation,
  type StaffInvitation,
} from "@/lib/api/staff";
import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import { formatDateTime } from "@/lib/utils";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useState } from "react";
import { z } from "zod";

const inviteSchema = z.object({
  inviteeName: z.string().trim().min(1, "Enter the person’s name").max(200),
  phone: z.string().trim().regex(/^\+[1-9]\d{7,14}$/, "Enter the phone in international format, for example +251911000000"),
  organizationUnitId: z.string().min(1, "Select an organization unit"),
  roleId: z.string().min(1, "Select a role"),
  accessScope: z.enum(["TENANT", "ORGANIZATION_UNIT", "SUBTREE"]),
});

export default function StaffInvitationsPage() {
  return (
    <div className="space-y-5">
      <PageHeader title="Staff invitations" description="Invite utility staff by phone. They finish setup from the SMS link and never need the Keycloak console." />
      <TenantAccess permission={Permission.staffInvite}>
        {(tenantId) => <StaffInvitations tenantId={tenantId} />}
      </TenantAccess>
    </div>
  );
}

function StaffInvitations({ tenantId }: { tenantId: string }) {
  const { can, isFallback } = useTenantPermissions(tenantId);
  const manage = !isFallback && can(Permission.staffManage);
  const client = useQueryClient();
  const [inviteUrl, setInviteUrl] = useState("");
  const invitations = useQuery({
    queryKey: ["staff-invitations", tenantId],
    queryFn: () => listStaffInvitations(tenantId),
  });
  const units = useQuery({
    queryKey: ["organization-units", tenantId],
    queryFn: () => listOrganizationUnits(tenantId),
    enabled: can(Permission.organizationRead),
  });
  const roles = useQuery({
    queryKey: ["roles", tenantId],
    queryFn: () => listRoles(tenantId),
    enabled: can(Permission.roleRead),
  });
  const invite = useMutation({
    mutationFn: (values: z.infer<typeof inviteSchema>) => createStaffInvitation(tenantId, values),
    onMutate: () => setInviteUrl(""),
    onSuccess: (created) => {
      setInviteUrl(created.inviteUrl);
      return client.invalidateQueries({ queryKey: ["staff-invitations", tenantId] });
    },
  });
  const resend = useMutation({
    mutationFn: (id: string) => resendStaffInvitation(tenantId, id),
    onMutate: () => setInviteUrl(""),
    onSuccess: (created) => {
      setInviteUrl(created.inviteUrl);
      return client.invalidateQueries({ queryKey: ["staff-invitations", tenantId] });
    },
  });
  const revoke = useMutation({
    mutationFn: (id: string) => revokeStaffInvitation(tenantId, id),
    onSuccess: () => {
      setInviteUrl("");
      return client.invalidateQueries({ queryKey: ["staff-invitations", tenantId] });
    },
  });
  const fields: DynamicFieldConfig<keyof z.infer<typeof inviteSchema>>[] = [
    { name: "inviteeName", label: "Full name", type: "text" },
    { name: "phone", label: "Phone", type: "text" },
    {
      name: "organizationUnitId", label: "Organization unit", type: "searchable-select", colSpan: 2,
      placeholder: "Select a unit",
      options: (units.data ?? []).map((unit) => ({ value: unit.id, label: `${unit.code} — ${unit.name}` })),
    },
    {
      name: "roleId", label: "Role", type: "searchable-select",
      placeholder: "Select a role",
      options: (roles.data ?? []).filter((role) => role.status === "ACTIVE").map((role) => ({
        value: role.id, label: role.name, description: role.code,
      })),
    },
    {
      name: "accessScope", label: "Access scope", type: "select",
      options: [
        { value: "TENANT", label: "Whole utility" },
        { value: "ORGANIZATION_UNIT", label: "This organization unit" },
        { value: "SUBTREE", label: "This unit and descendants" },
      ],
    },
  ];
  return (
    <>
      <SuccessBanner message={inviteUrl ? `Invitation sent. Setup link: ${inviteUrl}` : null} />
      <ErrorAlert message={staffActionError(invitations.error ?? invite.error ?? resend.error ?? revoke.error)} />
      <section className="panel space-y-3">
        <h2 className="font-semibold">Invite staff</h2>
        <DynamicForm schema={inviteSchema} fields={fields} defaultValues={{ accessScope: "TENANT" }}
          busy={invite.isPending} submitLabel="Send invitation" onSubmit={(values) => invite.mutate(values)} />
      </section>
      <DataTable<StaffInvitation>
        data={invitations.data ?? []}
        loading={invitations.isLoading}
        emptyMessage="No staff invitations yet."
        columns={[
          { accessorKey: "inviteeName", header: "Name" },
          { accessorKey: "phoneE164", header: "Phone" },
          { accessorKey: "status", header: "Status", cell: ({ row }) => <StatusBadge status={row.original.status} /> },
          { accessorKey: "expiresAt", header: "Expires", cell: ({ row }) => formatDateTime(row.original.expiresAt) },
          {
            id: "actions", header: "Actions",
            cell: ({ row }) => row.original.status === "PENDING" ? (
              <div className="flex gap-2">
                <button className="control" disabled={resend.isPending} onClick={() => resend.mutate(row.original.id)}>Resend</button>
                {manage && <button className="control text-rose-700" disabled={revoke.isPending}
                  onClick={() => revoke.mutate(row.original.id)}>Revoke</button>}
              </div>
            ) : "—",
          },
        ]}
      />
    </>
  );
}

function staffActionError(error: Error | null | undefined) {
  if (!error) return undefined;
  if (error.message.includes("beyond your authorized scope")) {
    return "You cannot invite someone with this role because it includes permissions your account does not have.";
  }
  return error.message;
}
