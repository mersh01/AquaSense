import type { Account, NextAuthConfig, Session } from "next-auth";
import type { JWT } from "next-auth/jwt";
import { afterEach, expect, it, vi } from "vitest";

const configure = vi.hoisted(() => vi.fn<(config: NextAuthConfig) => object>(() => ({})));
vi.mock("next-auth", () => ({ default: configure }));
vi.mock("next-auth/providers/keycloak", () => ({ default: (options: unknown) => options }));

afterEach(() => {
  vi.unstubAllEnvs();
  vi.resetModules();
  configure.mockClear();
});

it("uses PKCE with the public client, limits the browser session and rejects expired access", async () => {
  vi.stubEnv("AUTH_KEYCLOAK_SECRET", "");
  vi.stubEnv("AUTH_KEYCLOAK_ID", "water");
  vi.stubEnv("AUTH_KEYCLOAK_ISSUER", "https://identity.example.test/realms/water");
  await import("./auth");
  const config = configure.mock.calls[0][0];
  expect(config.providers[0]).toMatchObject({
    checks: ["pkce", "state"], client: { token_endpoint_auth_method: "none" },
  });
  const callbacks = config.callbacks as {
    jwt: (params: { token: JWT; account?: Account }) => Promise<JWT | null>;
    session: (params: { session: Session; token: JWT }) => Promise<Session>;
  };
  const account: Account = {
    provider: "keycloak", type: "oidc", providerAccountId: "operator-1",
    access_token: "fixture-access", id_token: "fixture-id", refresh_token: "fixture-refresh",
    expires_at: Math.floor(Date.now() / 1000) + 300,
  };
  const token = await callbacks.jwt({ token: {}, account });
  expect(token?.accessToken).toBe(account.access_token);
  const session = await callbacks.session({ session: { user: {}, expires: "" }, token: token! });
  expect(session.subject).toBe(account.providerAccountId);
  expect(JSON.stringify(session)).not.toContain("fixture-");
  expect(await callbacks.jwt({ token: { ...token, accessExpiresAt: Date.now() - 1, refreshToken: undefined } })).toBeNull();
  expect(await callbacks.jwt({ token: { accessToken: "legacy" } })).toBeNull();
  const cleared = await callbacks.session({ session: { user: {}, expires: "" }, token: null as unknown as JWT });
  expect(cleared.subject).toBeUndefined();
  expect(cleared.realmRoles).toEqual([]);
});
