"use client";

import { useSession } from "next-auth/react";

/** Keycloak realm role names from the current OIDC access token (UI hints only). */
export function useRealmRoles(): string[] {
  const { data: session } = useSession();
  return session?.realmRoles ?? [];
}

export function useIsPlatformOperator(): boolean {
  const roles = useRealmRoles();
  return roles.includes("PLATFORM_OPERATOR");
}

export function useHasPortalAccess(): boolean {
  const roles = useRealmRoles();
  return roles.includes("CUSTOMER_PORTAL") || roles.includes("customer_portal");
}