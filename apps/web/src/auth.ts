import NextAuth from "next-auth";
import Keycloak from "next-auth/providers/keycloak";
import { hasLiveAccess, keycloakLogoutUrl, realmRoles } from "@/lib/keycloak";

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
      if (account) {
        token.accessToken = account.access_token;
        token.accessExpiresAt = account.expires_at ? account.expires_at * 1000 : undefined;
        token.sub = account.providerAccountId;
      }
      return hasLiveAccess(token) ? token : null;
    },
    async session({ session, token }) {
      session.subject = token.sub;
      session.accessExpiresAt = token.accessExpiresAt;
      session.realmRoles = realmRoles(token.accessToken ?? "");
      session.logoutUrl = keycloakLogoutUrl();
      return session;
    },
  },
});