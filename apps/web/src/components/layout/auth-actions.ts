"use client";

import { clearDevTenantId } from "@/lib/dev/tenant-session";
import { signIn, signOut } from "next-auth/react";

export function workspaceReturnPath(value: string | null): string {
  if (!value || !value.startsWith("/") || value.startsWith("//")) return "/";
  const target = new URL(value, window.location.origin);
  if (target.origin !== window.location.origin || !/^\/(admin|platform|portal)(\/|$)/.test(target.pathname)) {
    return "/";
  }
  return target.pathname + target.search;
}

export async function signInAction(callbackUrl: string | null, renew = false) {
  if (renew) {
    await signOut({ redirect: false });
    clearDevTenantId();
  }
  await signIn("keycloak", { redirectTo: workspaceReturnPath(callbackUrl) });
}

export async function signOutAction(logoutUrl: string | undefined) {
  // Auth.js posts with CSRF protection and broadcasts the local logout to other tabs.
  const result = await signOut({ redirect: false, redirectTo: "/" });
  if (!result?.url || new URL(result.url, window.location.origin).pathname !== "/") {
    throw new Error("Unable to end the local session.");
  }
  clearDevTenantId();
  window.location.replace(logoutUrl ?? "/");
}