import { auth } from "@/auth";
import { NextResponse } from "next/server";

export default auth((request) => {
  if (!process.env.AUTH_KEYCLOAK_ISSUER) {
    return NextResponse.next();
  }
  if (!request.auth && request.nextUrl.pathname.startsWith("/admin")) {
    const signIn = new URL("/api/auth/signin", request.nextUrl.origin);
    signIn.searchParams.set("callbackUrl", request.nextUrl.pathname);
    return NextResponse.redirect(signIn);
  }
  return NextResponse.next();
});

export const config = {
  matcher: ["/admin/:path*"],
};