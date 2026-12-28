import { DetailDrawer, DynamicForm, ErrorAlert, LoadingState, type DynamicFieldConfig } from "@/components/shared";
import {
  createPlatformOperator, createPlatformTenant, createTenantAdministrator, listPlatformTenantMembers,
  revokePlatformTenantMembership, updatePlatformTenant, type PlatformTenant,
} from "@/lib/api/platform-tenants";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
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

const personSchema = z.object({
  fullName: z.string().trim().min(1, "Enter the person’s full name").max(200),
  phone: z.string().trim().regex(/^\+[1-9]\d{7,14}$/, "Enter the phone in international format, for example +251911000000"),
  email: z.string().trim().email("Enter a valid email address").max(255),
  password: z.string().min(8, "Use at least 8 characters"),
});

const personFields: DynamicFieldConfig<keyof z.infer<typeof personSchema>>[] = [
  { name: "fullName", label: "Full name", type: "text", colSpan: 2 },
  { name: "phone", label: "Phone", type: "text", description: "This becomes the sign-in username." },
  { name: "email", label: "Email", type: "text" },
  { name: "password", label: "Initial password", type: "text", colSpan: 2,
    description: "Share this password privately. The person signs in with the phone number." },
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
    mutationFn: (values: z.infer<typeof personSchema>) =>
      createTenantAdministrator(tenant.id, { ...values, initialRoleCode: "TENANT_ADMIN" }),
    onSuccess: (_, values) => {
      for (const key of ["tenant-members", "user-roles", "platform-workload", "tenant-workload", "platform-members"]) {
        void client.invalidateQueries({ queryKey: [key, tenant.id] });
      }
      void client.invalidateQueries({ queryKey: ["my-tenants"] });
      onSaved(`Created ${values.fullName} as administrator of ${tenant.name}. They can sign in with ${values.phone}.`);
    },
  });
  return (
    <DetailDrawer open title={`Create tenant admin — ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !grant.isPending && onClose()}>
      <p className="mb-3 text-sm text-slate-600">
        AquaSense creates the sign-in account and grants tenant administrator access. No Keycloak console step is required.
      </p>
      <DynamicForm schema={personSchema} fields={personFields} submitLabel="Create administrator"
        busy={grant.isPending} error={grant.error?.message} onSubmit={(values) => grant.mutate(values)} />
    </DetailDrawer>
  );
}

export function OperatorDrawer({ onClose, onSaved }: {
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const create = useMutation({
    mutationFn: createPlatformOperator,
    onSuccess: (_, values) => onSaved(`Created platform operator ${values.fullName}. They can sign in with ${values.phone}.`),
  });
  return (
    <DetailDrawer open title="Add platform operator" onClose={() => !create.isPending && onClose()}>
      <p className="mb-3 text-sm text-slate-600">
        Creates a sign-in account and assigns platform operator access. The first operator after deployment is still created once in Keycloak.
      </p>
      <DynamicForm schema={personSchema} fields={personFields} submitLabel="Create operator"
        busy={create.isPending} error={create.error?.message} onSubmit={(values) => create.mutate(values)} />
    </DetailDrawer>
  );
}

const revokeSchema = z.object({
  userId: z.string().min(1, "Select a member"),
});

export function RevokeMembershipDrawer({ tenant, onClose, onSaved }: {
  tenant: PlatformTenant;
  onClose: () => void;
  onSaved: (message: string) => void;
}) {
  const client = useQueryClient();
  const members = useQuery({
    queryKey: ["platform-members", tenant.id],
    queryFn: () => listPlatformTenantMembers(tenant.id),
  });
  const revoke = useMutation({
    mutationFn: (values: z.infer<typeof revokeSchema>) => revokePlatformTenantMembership(tenant.id, values.userId),
    onSuccess: () => {
      for (const key of ["tenant-members", "user-roles", "platform-workload", "tenant-workload", "platform-members"]) {
        void client.invalidateQueries({ queryKey: [key, tenant.id] });
      }
      void client.invalidateQueries({ queryKey: ["my-tenants"] });
      onSaved(`Revoked membership on ${tenant.name}.`);
    },
  });
  return (
    <DetailDrawer open title={`Revoke access — ${tenant.name}`} subtitle={tenant.code}
      onClose={() => !revoke.isPending && onClose()}>
      {members.isPending && <LoadingState label="Loading members…" />}
      <ErrorAlert message={members.error?.message} onRetry={() => void members.refetch()} />
      {members.data && (
        <DynamicForm schema={revokeSchema} fields={[{
          name: "userId", label: "Member", type: "searchable-select", colSpan: 2,
          placeholder: "Select a member",
          options: members.data.map((member) => ({
            value: member.id,
            label: member.fullName || member.email || "Unnamed member",
            description: member.email ?? undefined,
          })),
        }]}
          submitLabel="Revoke membership" busy={revoke.isPending} error={revoke.error?.message}
          onSubmit={(values) => revoke.mutate(values)} />
      )}
    </DetailDrawer>
  );
}
