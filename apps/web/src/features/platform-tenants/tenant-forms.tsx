import { DetailDrawer, DynamicForm, type DynamicFieldConfig } from "@/components/shared";
import {
  createPlatformTenant, grantPlatformTenantMembership, revokePlatformTenantMembership, updatePlatformTenant,
  type PlatformTenant,
} from "@/lib/api/platform-tenants";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { z } from "zod";

const createSchema = z.object({
  name: z.string().trim().min(1, "Enter a utility name").max(200),
  code: z.string().trim().toUpperCase().min(1, "Enter a utility code").max(50),
  timezone: z.string().trim().min(1, "Enter a time zone").max(100),
  currencyCode: z.string().trim().toUpperCase().regex(/^[A-Z]{3}$/, "Enter a three-letter currency code"),
});

const createFields: DynamicFieldConfig<keyof z.infer<typeof createSchema>>[] = [
  { name: "name", label: "Name", type: "text" },
  { name: "code", label: "Code", type: "text" },
  { name: "timezone", label: "Timezone", type: "text" },
  { name: "currencyCode", label: "Currency (ISO 4217)", type: "text" },
];

export function CreateTenantDrawer({ onClose, onCreated }: {
  onClose: () => void;
  onCreated: (tenant: PlatformTenant) => void;
}) {
  const create = useMutation({ mutationFn: createPlatformTenant, onSuccess: onCreated });
  return (
    <DetailDrawer open title="Create utility tenant" onClose={() => !create.isPending && onClose()}>
      <DynamicForm schema={createSchema} fields={createFields}
        defaultValues={{ timezone: "Africa/Addis_Ababa", currencyCode: "ETB" }}
        busy={create.isPending} error={create.error?.message} submitLabel="Create tenant"
        onSubmit={(values) => create.mutate(values)} />
    </DetailDrawer>
  );
}

const membershipSchema = z.object({
  identityProviderId: z.string().trim().min(1, "Enter the Keycloak subject").max(150),
  email: z.string().trim().email("Enter a valid email address").max(255),
  fullName: z.string().trim().min(1, "Enter the person’s full name").max(200),
  initialRoleCode: z.string().trim().max(100).optional(),
});

const membershipFields: DynamicFieldConfig<keyof z.infer<typeof membershipSchema>>[] = [
  {
    name: "identityProviderId", label: "Keycloak user ID", type: "text", colSpan: 2,
    description: "Copy the subject from the existing user’s details in Keycloak.",
  },
  { name: "fullName", label: "Full name", type: "text" },
  { name: "email", label: "Email", type: "text" },
  {
    name: "initialRoleCode", label: "Initial role code (optional)", type: "text", colSpan: 2,
    description: "Enter the exact role code configured for this utility or leave blank for its default member role.",
  },
];

const editSchema = z.object({
  name: z.string().trim().min(1, "Enter a utility name").max(200),
  contactEmail: z.string().trim().max(255).email().or(z.literal("")),
  contactPhone: z.string().trim().max(30),
});

export function EditTenantDrawer({ tenant, onClose, onSaved }: {
  tenant: PlatformTenant;
  onClose: () => void;
  onSaved: (tenant: PlatformTenant) => void;
}) {
  const save = useMutation({
    mutationFn: (values: z.infer<typeof editSchema>) => updatePlatformTenant(tenant.id, {
      name: values.name,
      contactEmail: values.contactEmail || undefined,
      contactPhone: values.contactPhone || undefined,
    }),
    onSuccess: onSaved,
  });
  return (
    <DetailDrawer open title={`Edit ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !save.isPending && onClose()}>
      <DynamicForm schema={editSchema} busy={save.isPending} error={save.error?.message} submitLabel="Save utility"
        defaultValues={{
          name: tenant.name, contactEmail: tenant.contactEmail ?? "", contactPhone: tenant.contactPhone ?? "",
        }}
        onSubmit={(values) => save.mutate(values)} fields={[
          { name: "name", label: "Name", type: "text", colSpan: 2 },
          { name: "contactEmail", label: "Contact email", type: "text" },
          { name: "contactPhone", label: "Contact phone", type: "text" },
        ]} />
    </DetailDrawer>
  );
}

export function MembershipDrawer({ tenant, onClose, onSaved }: {
  tenant: PlatformTenant;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const client = useQueryClient();
  const grant = useMutation({
    mutationFn: (values: z.infer<typeof membershipSchema>) =>
      grantPlatformTenantMembership(tenant.id, { ...values, initialRoleCode: values.initialRoleCode || undefined }),
    onSuccess: (_, values) => {
      for (const key of ["tenant-members", "user-roles", "platform-workload", "tenant-workload"]) {
        void client.invalidateQueries({ queryKey: [key, tenant.id] });
      }
      void client.invalidateQueries({ queryKey: ["my-tenants"] });
      onSaved(`Granted ${values.fullName} access to ${tenant.name}.`);
    },
  });
  return (
    <DetailDrawer open title={`Grant access — ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !grant.isPending && onClose()}>
      <DynamicForm schema={membershipSchema} fields={membershipFields} submitLabel="Grant membership"
        busy={grant.isPending} error={grant.error?.message} onSubmit={(values) => grant.mutate(values)} />
    </DetailDrawer>
  );
}

const revokeSchema = z.object({
  userId: z.string().trim().pipe(z.guid("Enter the application user UUID.")),
});

export function RevokeMembershipDrawer({ tenant, onClose, onSaved }: {
  tenant: PlatformTenant;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const client = useQueryClient();
  const revoke = useMutation({
    mutationFn: (values: z.infer<typeof revokeSchema>) => revokePlatformTenantMembership(tenant.id, values.userId),
    onSuccess: () => {
      for (const key of ["tenant-members", "user-roles", "platform-workload", "tenant-workload"]) {
        void client.invalidateQueries({ queryKey: [key, tenant.id] });
      }
      void client.invalidateQueries({ queryKey: ["my-tenants"] });
      onSaved(`Revoked membership on ${tenant.name}.`);
    },
  });
  return (
    <DetailDrawer open title={`Revoke access — ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !revoke.isPending && onClose()}>
      <p className="mb-3 text-sm text-slate-600">Enter the AquaSense user ID from Roles & Users, not the Keycloak subject.</p>
      <DynamicForm schema={revokeSchema} fields={[{ name: "userId", label: "User ID", type: "text", colSpan: 2 }]}
        submitLabel="Revoke membership" busy={revoke.isPending} error={revoke.error?.message}
        onSubmit={(values) => revoke.mutate(values)} />
    </DetailDrawer>
  );
}
