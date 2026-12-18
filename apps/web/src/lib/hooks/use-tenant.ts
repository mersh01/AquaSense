"use client";

import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { getDevTenantId } from "@/lib/dev/tenant-session";
import { hasPermission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import { useEffect, useState } from "react";

export function useActiveTenantId(): string | null {
  const [tenantId, setTenantId] = useState<string | null>(null);

  useEffect(() => {
    const sync = () => setTenantId(getDevTenantId());
    sync();
    window.addEventListener("aquasense-tenant-changed", sync);
    return () => window.removeEventListener("aquasense-tenant-changed", sync);
  }, []);

  return tenantId;
}

export function useTenantPermissions(tenantId: string | null) {
  const query = useQuery({
    queryKey: ["tenant-permissions", tenantId],
    queryFn: () => fetchCurrentUserPermissions(tenantId!),
    enabled: Boolean(tenantId),
    retry: false,
  });

  const permissionCodes = query.data?.permissionCodes ?? null;

  function can(code: string): boolean {
    if (!tenantId) return false;
    if (permissionCodes === null) return true;
    return hasPermission(permissionCodes, code);
  }

  return {
    permissionCodes,
    isLoading: query.isLoading,
    can,
  };
}
