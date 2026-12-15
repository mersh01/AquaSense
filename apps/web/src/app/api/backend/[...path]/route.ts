import { resolveBackendAuthorizationHeader } from "@/lib/backend-auth";
import { NextRequest, NextResponse } from "next/server";

const BACKEND_BASE =
  process.env.AQUASENSE_BACKEND_URL ?? "http://localhost:8080/api/v1";

async function proxy(request: NextRequest, pathSegments: string[]) {
  const authorization = await resolveBackendAuthorizationHeader();
  if (!authorization) {
    return NextResponse.json(
      {
        error:
          "No backend credentials: sign in with Keycloak or set AQUASENSE_API_USERNAME / AQUASENSE_API_PASSWORD",
      },
      { status: 500 },
    );
  }

  const targetPath = pathSegments.join("/");
  const url = `${BACKEND_BASE}/${targetPath}${request.nextUrl.search}`;

  const headers = new Headers();
  headers.set("Authorization", authorization);
  const tenantId = request.headers.get("x-tenant-id");
  if (tenantId) {
    headers.set("X-Tenant-ID", tenantId);
  }
  const contentType = request.headers.get("content-type");
  if (contentType) {
    headers.set("Content-Type", contentType);
  }

  const init: RequestInit = {
    method: request.method,
    headers,
    cache: "no-store",
  };

  if (request.method !== "GET" && request.method !== "HEAD") {
    init.body = await request.text();
  }

  const backendResponse = await fetch(url, init);
  const body = await backendResponse.text();
  return new NextResponse(body, {
    status: backendResponse.status,
    headers: {
      "Content-Type":
        backendResponse.headers.get("content-type") ?? "application/json",
    },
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

export async function PATCH(request: NextRequest, context: RouteContext) {
  const { path } = await context.params;
  return proxy(request, path);
}