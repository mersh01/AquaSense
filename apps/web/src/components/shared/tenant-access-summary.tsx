"use client";

import { useTenantPermissions } from "@/lib/hooks/use-tenant";
import { Permission } from "@/lib/permissions";
import Link from "next/link";

const MANAGE_CHECKS: { label: string; code: string }[] = [
  { label: "Inventory items", code: Permission.inventoryItemManage },
  { label: "Customers", code: Permission.customerCreate },
  { label: "Organization units", code: Permission.organizationManage },
  { label: "Tenant settings", code: Permission.tenantSettingsManage },
  { label: "Role assignments", code: Permission.roleManage },
];

export function TenantAccessSummary({ tenantId }: { tenantId: string }) {
  const access = useTenantPermissions(tenantId);
  const codes = access.permissionCodes ?? [];
  const manageCount = MANAGE_CHECKS.filter(({ code }) => access.can(code)).length;

  if (access.isLoading) {
    return (
      <section className="panel text-sm text-slate-600" aria-busy="true">
        Loading access for this utility…
      </section>
    );
  }

  if (access.isError && !access.isFallback) {
    return (
      <section className="panel border border-rose-200 bg-rose-50/80 text-sm text-rose-900">
        Could not load permissions for the selected utility. Sign in again or pick another tenant in the header.
      </section>
    );
  }

  const missingManage = manageCount === 0;

  return (
    <section className="panel space-y-3 text-sm">
      <h2 className="font-semibold text-slate-900">Your access on this utility</h2>
      <p className="text-slate-600">
        The app shows <strong>Create / New / Add</strong> actions only when AquaSense permission codes are granted for the
        active tenant ({codes.length} codes loaded). This is separate from Keycloak realm roles.
      </p>
      {missingManage ? (
        <p className="rounded-md border border-amber-300 bg-amber-50 px-3 py-2 text-amber-950">
          <strong>Keycloak role <code className="text-xs">TENANT_ADMIN</code> alone does not enable admin buttons.</strong>{" "}
          Assign the AquaSense role <strong>TENANT_ADMIN</strong> on this utility (PostgreSQL user-role assignment), usually
          via{" "}
          <Link href="/platform/tenants" className="font-medium text-sky-800 underline">
            Platform → Tenants → Grant access
          </Link>{" "}
          with initial role <strong>TENANT_ADMIN</strong>, or ask someone with{" "}
          <Link href="/admin/roles" className="font-medium text-sky-800 underline">
            Admin → Roles
          </Link>{" "}
          access.
        </p>
      ) : null}
      <ul className="grid gap-1 sm:grid-cols-2">
        {MANAGE_CHECKS.map(({ label, code }) => (
          <li key={code} className="flex items-center gap-2 text-slate-700">
            <span aria-hidden>{access.can(code) ? "✓" : "—"}</span>
            {label}
          </li>
        ))}
      </ul>
      {access.can(Permission.inventoryItemManage) ? (
        <p className="text-emerald-900">
          Inventory <strong>New item</strong> should appear on{" "}
          <Link href="/admin/inventory" className="font-medium text-sky-800 underline">
            Admin → Inventory
          </Link>{" "}
          (left column). Restart the web app if you deployed an older build.
        </p>
      ) : null}
    </section>
  );
}