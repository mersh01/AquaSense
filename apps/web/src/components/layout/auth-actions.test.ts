import { getDevTenantId, setDevTenantId } from "@/lib/dev/tenant-session";
import { keycloakLogoutUrl, realmRoles } from "@/lib/keycloak";
import { signIn, signOut } from "next-auth/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { signInAction, signOutAction, workspaceReturnPath } from "./auth-actions";

vi.mock("next-auth/react", () => ({ signIn: vi.fn(), signOut: vi.fn() }));

afterEach(() => {
  vi.unstubAllEnvs();
  vi.unstubAllGlobals();
  vi.clearAllMocks();
});

describe("Keycloak navigation", () => {
  it("preserves protected deep links, not external or auth redirects", async () => {
    const path = "/admin/alerts?status=OPEN";
    await signInAction(path);
    expect(signIn).toHaveBeenCalledWith("keycloak", { redirectTo: path });
    for (const value of [null, "//example.test", "/\\example.test", "/api/auth/signout", "/portal/../auth/error"]) {
      expect(workspaceReturnPath(value)).toBe("/");
    }
  });

  it("clears the app session and selection before leaving for Keycloak", async () => {
    vi.stubEnv("AUTH_KEYCLOAK_ISSUER", "https://identity.example.test/realms/water/");
    vi.stubEnv("AUTH_KEYCLOAK_ID", "web");
    vi.stubEnv("AUTH_URL", "https://water.example.test");
    const logout = keycloakLogoutUrl()!;
    expect(logout).toBe("https://identity.example.test/realms/water/protocol/openid-connect/logout?client_id=web&post_logout_redirect_uri=https%3A%2F%2Fwater.example.test%2F");
    setDevTenantId("utility");
    const replace = vi.fn(() => expect(getDevTenantId()).toBeNull());
    vi.stubGlobal("window", {
      sessionStorage: window.sessionStorage,
      dispatchEvent: window.dispatchEvent.bind(window),
      location: { origin: "https://water.example.test", replace },
    });
    vi.mocked(signOut).mockResolvedValueOnce({ url: "/" });
    await signOutAction(logout);
    expect(signOut).toHaveBeenCalledWith({ redirect: false, redirectTo: "/" });
    expect(replace).toHaveBeenCalledWith(logout);
  });

  it("does not report successful logout if the local session could not be cleared", async () => {
    vi.mocked(signOut).mockResolvedValueOnce({ url: "/auth/error" });
    await expect(signOutAction("https://identity.example.test/logout")).rejects.toThrow("local session");
  });

  it("only exposes string realm role hints and handles missing claims", () => {
    const payload = btoa(JSON.stringify({ realm_access: { roles: ["operator", null, 9] } }));
    expect(realmRoles(`header.${payload}.signature`)).toEqual(["operator"]);
    expect(realmRoles("opaque")).toEqual([]);
  });
});
