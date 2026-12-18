import { auth } from "@/auth";

function basicAuthHeader(): string | null {
  const username = process.env.AQUASENSE_API_USERNAME;
  const password = process.env.AQUASENSE_API_PASSWORD;
  if (!username || !password) {
    return null;
  }
  const token = Buffer.from(`${username}:${password}`).toString("base64");
  return `Basic ${token}`;
}

/** Prefers the signed-in user's OIDC access token; falls back to dev basic credentials. */
export async function resolveBackendAuthorizationHeader(): Promise<string | null> {
  if (process.env.AUTH_KEYCLOAK_ISSUER) {
    const session = await auth();
    if (session?.accessToken) {
      return `Bearer ${session.accessToken}`;
    }
  }
  return basicAuthHeader();
}