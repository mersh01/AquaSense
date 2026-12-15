"use client";

import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission, Permission } from "@/lib/permissions";
import Link from "next/link";
import { useEffect, useState } from "react";

/**
 * Tenant-scoped navigation from the current user's permission catalog.
 * When no tenant is selected or permissions cannot be loaded (typical dev basic-auth),
 * organization admin links remain visible; the backend still enforces access.
 */
export function AdminNav() {
  const [organizationVisible, setOrganizationVisible] = useState(true);

  useEffect(() => {
    function refresh() {
      const tenantId = getDevTenantId();
      if (!tenantId) {
        setOrganizationVisible(true);
        return;
      }
      void fetchCurrentUserPermissions(tenantId)
        .then((result) => {
          setOrganizationVisible(
            hasPermission(result.permissionCodes, Permission.organizationRead),
          );
        })
        .catch(() => {
          setOrganizationVisible(true);
        });
    }
    refresh();
    window.addEventListener("aquasense-tenant-changed", refresh);
    return () => window.removeEventListener("aquasense-tenant-changed", refresh);
  }, []);

  if (!organizationVisible) {
    return null;
  }

  return (
    <Link
      href="/admin/organization"
      className="text-slate-600 hover:text-sky-800"
    >
      Organization
    </Link>
  );
}