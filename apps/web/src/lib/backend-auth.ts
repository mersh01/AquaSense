import { getToken } from "next-auth/jwt";
import { hasLiveAccess } from "./keycloak";

function basicAuthHeader(): string | null {
  const username = process.env.AQUASENSE_API_USERNAME;
  const password = process.env.AQUASENSE_API_PASSWORD;
  if (!username || !password) {
    return null;
  }
  const token = Buffer.from(`${username}:${password}`).toString("base64");
  return `Basic ${token}`;
}

/** Basic credentials require explicit local opt-in and are blocked in production. */
export async function resolveBackendAuthorizationHeader(request: Request): Promise<string | null> {
  if (process.env.AUTH_KEYCLOAK_ISSUER) {
    const secret = process.env.AUTH_SECRET;
    if (!secret) return null;
    // Only accept the encrypted Auth.js session cookie, not an inbound Authorization header.
    const token = await getToken({
      req: { headers: { cookie: request.headers.get("cookie") ?? "" } },
      secureCookie: new URL(process.env.AUTH_URL ?? request.url).protocol === "https:",
      secret,
    });
    return hasLiveAccess(token) ? `Bearer ${token.accessToken}` : null;
  }
  if (process.env.NODE_ENV === "production") {
    return null;
  }
  if (process.env.AQUASENSE_ALLOW_BASIC_BACKEND_AUTH !== "true") {
    return null;
  }
  return basicAuthHeader();
}