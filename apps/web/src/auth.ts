import NextAuth from "next-auth";
import Keycloak from "next-auth/providers/keycloak";
import { accessTokenClaims, hasLiveAccess, keycloakLogoutUrl, realmRoles } from "@/lib/keycloak";
import { refreshKeycloakAccessToken } from "@/lib/keycloak-token-refresh";

export const { handlers, auth, signIn, signOut } = NextAuth({
  trustHost: true,
  pages: {
    signIn: "/",
    error: "/auth/error",
  },
  providers: [
    Keycloak({
      clientId: process.env.AUTH_KEYCLOAK_ID,
      clientSecret: process.env.AUTH_KEYCLOAK_SECRET,
      client: {
        token_endpoint_auth_method: process.env.AUTH_KEYCLOAK_SECRET ? "client_secret_basic" : "none",
      },
      checks: ["pkce", "state"],
      issuer: process.env.AUTH_KEYCLOAK_ISSUER,
    }),
  ],
  callbacks: {
    async jwt({ token, account }) {
      if (account?.access_token) {
        const claims = accessTokenClaims(account.access_token);
        token.accessToken = account.access_token;
        token.refreshToken = account.refresh_token;
        token.accessExpiresAt =
          (account.expires_at ? account.expires_at * 1000 : undefined) ?? claims.expMs;
        token.sub = claims.sub ?? account.providerAccountId;
        return hasLiveAccess(token) ? token : null;
      }
      if (hasLiveAccess(token)) {
        return token;
      }
      if (!token.refreshToken) {
        return null;
      }
      const refreshed = await refreshKeycloakAccessToken(token);
      return refreshed && hasLiveAccess(refreshed) ? refreshed : null;
    },
    async session({ session, token }) {
      if (!token || !hasLiveAccess(token)) {
        session.subject = undefined;
        session.accessExpiresAt = undefined;
        session.realmRoles = [];
        session.logoutUrl = keycloakLogoutUrl();
        return session;
      }
      session.subject = token.sub;
      session.accessExpiresAt = token.accessExpiresAt;
      session.realmRoles = realmRoles(token.accessToken ?? "");
      session.logoutUrl = keycloakLogoutUrl();
      return session;
    },
  },
});