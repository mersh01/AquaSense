import { auth } from "@/auth";
import { NextResponse } from "next/server";

export default auth((request) => {
  if (!process.env.AUTH_KEYCLOAK_ISSUER) {
    return NextResponse.next();
  }
  if (!request.auth?.subject) {
    const signIn = new URL("/", process.env.AUTH_URL ?? request.nextUrl.origin);
    signIn.searchParams.set("callbackUrl", request.nextUrl.pathname + request.nextUrl.search);
    return NextResponse.redirect(signIn);
  }
  return NextResponse.next();
});

export const config = {
  matcher: ["/admin/:path*", "/portal/:path*", "/platform/:path*"],
};