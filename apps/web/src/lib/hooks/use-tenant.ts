"use client";

import { useOidcEnabled } from "@/components/providers/session-provider";
import { ApiError } from "@/lib/api/http";
import { fetchCurrentUserPermissions } from "@/lib/api/permissions";
import { fetchMyTenants } from "@/lib/api/tenants";
import { getDevTenantId, TENANT_CHANGED_EVENT } from "@/lib/dev/tenant-session";
import { hasPermission } from "@/lib/permissions";
import { useQuery } from "@tanstack/react-query";
import { createContext, useContext, useSyncExternalStore } from "react";

export const ActiveMemberships = createContext<ReadonlySet<string> | null>(null);

/** In OIDC mode only the shell initiates loading. The picker observes the same cache. */
export function useTenantMemberships(enabled: boolean) {
  return useQuery({
    queryKey: ["my-tenants"],
    queryFn: fetchMyTenants,
    enabled,
    retry: false,
    retryOnMount: false,
    select: activeMemberships,
  });
}

function activeMemberships(rows: Awaited<ReturnType<typeof fetchMyTenants>>) {
  return rows.filter((row) => row.membershipStatus === "ACTIVE");
}

function subscribe(sync: () => void) {
  window.addEventListener(TENANT_CHANGED_EVENT, sync);
  return () => window.removeEventListener(TENANT_CHANGED_EVENT, sync);
}

export function useActiveTenantId(): string | null {
  const memberships = useContext(ActiveMemberships);
  const selected = useSyncExternalStore(subscribe, getDevTenantId, () => null);
  return selected && memberships && !memberships.has(selected) ? null : selected;
}

function isAuthDeniedError(error: unknown): boolean {
  return error instanceof ApiError && (error.status === 401 || error.status === 403);
}

export function useTenantPermissions(tenantId: string | null) {
  const query = useQuery({
    queryKey: ["tenant-permissions", tenantId],
    queryFn: () => fetchCurrentUserPermissions(tenantId!),
    enabled: Boolean(tenantId),
    retry: false,
  });

  const permissionCodes = query.data?.tenantId === tenantId ? query.data.permissionCodes : null;
  const authDenied = query.isError && isAuthDeniedError(query.error);
  // Dev basic-auth users without an application user row trigger a 500 on /users/me/permissions;
  // allow UI visibility in that non-auth-denied dev fallback while backend remains authoritative.
  const oidcEnabled = useOidcEnabled();
  const isDevFallback = !oidcEnabled && query.error instanceof ApiError && query.error.status === 500;

  function can(code: string): boolean {
    if (!tenantId) return false;
    if (query.isSuccess && permissionCodes !== null) {
      return hasPermission(permissionCodes, code);
    }
    if (isDevFallback) {
      return true;
    }
    return false;
  }

  function canAny(...codes: string[]): boolean {
    return codes.some((code) => can(code));
  }

  return {
    permissionCodes,
    isLoading: Boolean(tenantId) && query.isLoading,
    isError: query.isError,
    isFallback: isDevFallback,
    authDenied,
    error: query.error,
    can,
    canAny,
  };
}
