import type { JWT } from "next-auth/jwt";

/** Refresh Keycloak access tokens using the OAuth2 refresh_token grant (server-side only). */
export async function refreshKeycloakAccessToken(
  token: JWT & { refreshToken?: string },
): Promise<(JWT & { accessToken: string; accessExpiresAt: number }) | null> {
  const issuer = process.env.AUTH_KEYCLOAK_ISSUER?.replace(/\/$/, "");
  const clientId = process.env.AUTH_KEYCLOAK_ID;
  if (!issuer || !clientId || !token.refreshToken) {
    return null;
  }

  const params = new URLSearchParams({
    grant_type: "refresh_token",
    client_id: clientId,
    refresh_token: token.refreshToken,
  });
  const secret = process.env.AUTH_KEYCLOAK_SECRET;
  if (secret) {
    params.set("client_secret", secret);
  }

  const response = await fetch(`${issuer}/protocol/openid-connect/token`, {
    method: "POST",
    headers: { "content-type": "application/x-www-form-urlencoded" },
    body: params,
  });
  if (!response.ok) {
    return null;
  }

  const payload = (await response.json()) as {
    access_token?: string;
    refresh_token?: string;
    expires_in?: number;
  };
  if (!payload.access_token || payload.expires_in == null) {
    return null;
  }

  return {
    ...token,
    accessToken: payload.access_token,
    refreshToken: payload.refresh_token ?? token.refreshToken,
    accessExpiresAt: Date.now() + payload.expires_in * 1000,
  };
}