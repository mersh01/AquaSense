import type { JWT } from "next-auth/jwt";

type AccessTokenClaims = {
  sub?: string;
  expMs?: number;
};

function decodeAccessTokenPayload(accessToken: string): Record<string, unknown> | null {
  try {
    const payload = accessToken.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    const bytes = Uint8Array.from(atob(payload), (c) => c.charCodeAt(0));
    return JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>;
  } catch {
    return null;
  }
}

export function accessTokenClaims(accessToken: string): AccessTokenClaims {
  const payload = decodeAccessTokenPayload(accessToken);
  if (!payload) {
    return {};
  }
  const sub = payload.sub;
  const exp = payload.exp;
  return {
    sub: typeof sub === "string" ? sub : undefined,
    expMs: typeof exp === "number" ? exp * 1000 : undefined,
  };
}

export function hasLiveAccess(token: JWT | null): token is JWT & { accessToken: string; accessExpiresAt: number } {
  return Boolean(token?.accessToken && token.accessExpiresAt && token.accessExpiresAt > Date.now());
}

// Navigation hints only. Spring validates the bearer token and authorizes every request.
export function realmRoles(accessToken: string): string[] {
  try {
    const realmAccess = decodeAccessTokenPayload(accessToken)?.realm_access as { roles?: unknown } | undefined;
    const roleList = realmAccess?.roles;
    return Array.isArray(roleList) ? roleList.filter((role): role is string => typeof role === "string") : [];
  } catch {
    return [];
  }
}

// Keycloak asks the user to confirm logout when no id_token_hint is supplied.
// Keep credentials out of the navigation URL, browser history and server logs.
export function keycloakLogoutUrl(): string | undefined {
  const issuer = process.env.AUTH_KEYCLOAK_ISSUER;
  const clientId = process.env.AUTH_KEYCLOAK_ID;
  if (!issuer || !clientId) return undefined;
  const url = new URL(`${issuer.replace(/\/$/, "")}/protocol/openid-connect/logout`);
  url.searchParams.set("client_id", clientId);
  if (process.env.AUTH_URL) {
    url.searchParams.set("post_logout_redirect_uri", new URL("/", process.env.AUTH_URL).href);
  }
  return url.href;
}
