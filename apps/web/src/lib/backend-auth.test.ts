import { afterEach, describe, expect, it, vi } from "vitest";
import { resolveBackendAuthorizationHeader } from "./backend-auth";

const getToken = vi.hoisted(() => vi.fn());
vi.mock("next-auth/jwt", () => ({ getToken }));

afterEach(() => vi.unstubAllEnvs());

describe("web authentication mode", () => {
  it("does not fall back to shared basic credentials without explicit local opt-in", async () => {
    vi.stubEnv("NODE_ENV", "development");
    vi.stubEnv("AQUASENSE_API_USERNAME", "example");
    vi.stubEnv("AQUASENSE_API_PASSWORD", "fixture");
    const request = new Request("http://localhost/api/backend/users/me");
    expect(await resolveBackendAuthorizationHeader(request)).toBeNull();

    vi.stubEnv("AQUASENSE_ALLOW_BASIC_BACKEND_AUTH", "true");
    expect(await resolveBackendAuthorizationHeader(request)).toBe("Basic ZXhhbXBsZTpmaXh0dXJl");
  });

  it("rejects basic backend auth in production even when opted in", async () => {
    vi.stubEnv("NODE_ENV", "production");
    vi.stubEnv("AQUASENSE_ALLOW_BASIC_BACKEND_AUTH", "true");
    vi.stubEnv("AQUASENSE_API_USERNAME", "example");
    vi.stubEnv("AQUASENSE_API_PASSWORD", "fixture");
    const request = new Request("http://localhost/api/backend/users/me");
    expect(await resolveBackendAuthorizationHeader(request)).toBeNull();
  });

  it("never substitutes a development identity for a missing OIDC session", async () => {
    vi.stubEnv("AUTH_KEYCLOAK_ISSUER", "https://identity.example.test");
    vi.stubEnv("AUTH_SECRET", "fixture");
    vi.stubEnv("AUTH_URL", "https://app.example.test");
    vi.stubEnv("AQUASENSE_API_USERNAME", "example");
    vi.stubEnv("AQUASENSE_API_PASSWORD", "fixture");
    const request = new Request("http://localhost/api/backend/users/me/tenants", {
      headers: { cookie: "session=fixture", Authorization: "Bearer ignored" },
    });
    getToken.mockResolvedValueOnce(null)
      .mockResolvedValueOnce({ accessToken: "expired", accessExpiresAt: Date.now() - 1 })
      .mockResolvedValueOnce({ accessToken: "test-token", accessExpiresAt: Date.now() + 60000 });
    expect(await resolveBackendAuthorizationHeader(request)).toBeNull();
    expect(await resolveBackendAuthorizationHeader(request)).toBeNull();
    expect(await resolveBackendAuthorizationHeader(request)).toBe("Bearer test-token");
    expect(getToken).toHaveBeenCalledWith({
      secret: "fixture", secureCookie: true, req: { headers: { cookie: "session=fixture" } },
    });
  });
});
