"use client";

import { useSession } from "next-auth/react";
import { useMemo } from "react";

function decodeJwtPayload(token: string): Record<string, unknown> | null {
  try {
    const segment = token.split(".")[1];
    if (!segment) {
      return null;
    }
    const normalized = segment.replace(/-/g, "+").replace(/_/g, "/");
    if (typeof atob !== "function") {
      return null;
    }
    const json = atob(normalized);
    return JSON.parse(json) as Record<string, unknown>;
  } catch {
    return null;
  }
}

function extractRealmRoles(payload: Record<string, unknown> | null): string[] {
  if (!payload) {
    return [];
  }
  const realmAccess = payload.realm_access;
  if (!realmAccess || typeof realmAccess !== "object") {
    return [];
  }
  const roles = (realmAccess as { roles?: unknown }).roles;
  if (!Array.isArray(roles)) {
    return [];
  }
  return roles.filter((r): r is string => typeof r === "string");
}

/** Keycloak realm role names from the current OIDC access token (UI hints only). */
export function useRealmRoles(): string[] {
  const { data: session } = useSession();
  return useMemo(() => {
    const token = session?.accessToken;
    if (!token) {
      return [];
    }
    return extractRealmRoles(decodeJwtPayload(token));
  }, [session?.accessToken]);
}

export function useIsPlatformOperator(): boolean {
  const roles = useRealmRoles();
  return roles.includes("PLATFORM_OPERATOR");
}

export function useHasPortalAccess(): boolean {
  const roles = useRealmRoles();
  return roles.includes("CUSTOMER_PORTAL") || roles.includes("customer_portal");
}