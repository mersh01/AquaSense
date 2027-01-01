import { resolveBackendAuthorizationHeader } from "@/lib/backend-auth";
import { NextRequest, NextResponse } from "next/server";

const BACKEND_BASE =
  process.env.AQUASENSE_BACKEND_URL ?? "http://localhost:8080/api/v1";

async function proxy(request: NextRequest, pathSegments: string[]) {
  const targetPath = pathSegments.join("/");
  const publicPath = targetPath.startsWith("public/onboarding")
    || targetPath.startsWith("public/translations")
    || targetPath.startsWith("public/languages");
  const authorization = publicPath ? null : await resolveBackendAuthorizationHeader(request);
  if (!publicPath && !authorization) {
    if (process.env.AUTH_KEYCLOAK_ISSUER) {
      return NextResponse.json({ error: "Sign in to continue." }, { status: 401 });
    }
    return NextResponse.json(
      {
        error:
          "No backend credentials: sign in with Keycloak or set AQUASENSE_API_USERNAME / AQUASENSE_API_PASSWORD",
      },
      { status: 500 },
    );
  }

  const url = `${BACKEND_BASE}/${targetPath}${request.nextUrl.search}`;

  const headers = new Headers();
  if (authorization) {
    headers.set("Authorization", authorization);
  }
  const tenantId = request.headers.get("x-tenant-id");
  if (tenantId) {
    headers.set("X-Tenant-ID", tenantId);
  }
  const contentType = request.headers.get("content-type");
  if (contentType) {
    headers.set("Content-Type", contentType);
  }
  const accept = request.headers.get("accept");
  if (accept) {
    headers.set("Accept", accept);
  }

  const init: RequestInit = {
    method: request.method,
    headers,
    cache: "no-store",
  };

  if (request.method !== "GET" && request.method !== "HEAD") {
    const bodyBuffer = await request.arrayBuffer();
    if (bodyBuffer.byteLength > 0) {
      init.body = bodyBuffer;
    }
  }

  const backendResponse = await fetch(url, init);
  const responseHeaders = new Headers();
  const resContentType = backendResponse.headers.get("content-type");
  if (resContentType) {
    responseHeaders.set("Content-Type", resContentType);
  }
  const disposition = backendResponse.headers.get("content-disposition");
  if (disposition) {
    responseHeaders.set("Content-Disposition", disposition);
  }

  if (backendResponse.status === 204) {
    return new NextResponse(null, { status: 204, headers: responseHeaders });
  }

  const body = await backendResponse.arrayBuffer();
  return new NextResponse(body, {
    status: backendResponse.status,
    headers: responseHeaders,
  });
}

type RouteContext = { params: Promise<{ path: string[] }> };

export async function GET(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}

export async function POST(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}

export async function PUT(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}

export async function PATCH(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}

export async function DELETE(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}
