import "next-auth";
import "next-auth/jwt";

declare module "next-auth" {
  interface Session {
    subject?: string;
    realmRoles?: string[];
    logoutUrl?: string;
    accessExpiresAt?: number;
  }
}

declare module "next-auth/jwt" {
  interface JWT {
    accessToken?: string;
    accessExpiresAt?: number;
    refreshToken?: string;
  }
}