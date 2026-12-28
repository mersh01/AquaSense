import { EmptyState } from "@/components/shared";
import Link from "next/link";

export function InventoryManageHint({
  canManageItem,
  canManageLocation,
  canMoveStock,
}: {
  canManageItem: boolean;
  canManageLocation: boolean;
  canMoveStock: boolean;
}) {
  if (canManageItem && canManageLocation && canMoveStock) return null;

  const missing: string[] = [];
  if (!canManageItem) missing.push("create and edit catalog items (inventory.item.manage)");
  if (!canManageLocation) missing.push("create stock locations (inventory.location.manage)");
  if (!canMoveStock) {
    missing.push("receive, issue, and transfer stock (inventory.movement.manage / inventory.serial.manage)");
  }

  return (
    <section className="panel space-y-3 border border-amber-200 bg-amber-50/80">
      <h2 className="font-semibold text-amber-950">Setup actions need admin access</h2>
      <p className="text-sm text-amber-900">
        You can browse inventory lists, but this account cannot {missing.join("; ")} for the selected utility.
      </p>
      <p className="text-sm text-amber-900">
        A <strong>Keycloak</strong> realm role named <code className="text-xs">TENANT_ADMIN</code> does <strong>not</strong>{" "}
        turn on these forms. AquaSense needs a <strong>tenant role assignment</strong> in the database (same code{" "}
        <strong>TENANT_ADMIN</strong>). Grant it via{" "}
        <Link href="/platform/tenants" className="font-medium text-sky-800 underline">
          Platform → Tenants → Grant access
        </Link>{" "}
        (initial role <strong>TENANT_ADMIN</strong>) or{" "}
        <Link href="/admin/roles" className="font-medium text-sky-800 underline">
          Admin → Roles
        </Link>
        . See <Link href="/admin/settings" className="font-medium text-sky-800 underline">Tenant Settings</Link> for an
        access summary.
      </p>
      <p className="text-sm text-amber-900">
        Also confirm a utility is selected in the header tenant picker — without an active membership the page cannot load
        inventory data.
      </p>
    </section>
  );
}

export function InventoryNoActionsAside() {
  return (
    <EmptyState
      title="No inventory actions for this account"
      description="You only have read access here. Tenant administrators see New item, stock locations, and stock operations in this column."
    />
  );
}