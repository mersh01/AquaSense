"use client";

import { EmptyState } from "@/components/shared";
import { useTranslations } from "next-intl";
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
  const t = useTranslations();
  if (canManageItem && canManageLocation && canMoveStock) return null;

  const missing: string[] = [];
  if (!canManageItem) missing.push(t("inventory.missingItems"));
  if (!canManageLocation) missing.push(t("inventory.missingLocations"));
  if (!canMoveStock) {
    missing.push(t("inventory.missingStock"));
  }

  return (
    <section className="panel space-y-3 border border-amber-200 bg-amber-50/80">
      <h2 className="font-semibold text-amber-950">{t("inventory.setupNeedsAdmin")}</h2>
      <p className="text-sm text-amber-900">
        {t("inventory.browseOnly", { missing: missing.join("; ") })}
      </p>
      <p className="text-sm text-amber-900">
        {t("inventory.hintRoleHelp")}{" "}
        <Link href="/platform/tenants" className="font-medium text-sky-800 underline">
          {t("inventory.hintGrantAccess")}
        </Link>
        {" · "}
        <Link href="/admin/roles" className="font-medium text-sky-800 underline">
          {t("inventory.hintAdminRoles")}
        </Link>
        {" · "}
        <Link href="/admin/settings" className="font-medium text-sky-800 underline">
          {t("inventory.hintTenantSettings")}
        </Link>
      </p>
      <p className="text-sm text-amber-900">
        {t("inventory.hintSelectUtility")}
      </p>
    </section>
  );
}

export function InventoryNoActionsAside() {
  const t = useTranslations();
  return (
    <EmptyState
      title={t("inventory.noActions")}
      description={t("inventory.readOnly")}
    />
  );
}
