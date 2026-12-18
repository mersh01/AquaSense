export class ApiError extends Error {
  readonly status: number;
  readonly detail?: string;
  readonly title?: string;

  constructor(status: number, message: string, detail?: string, title?: string) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.detail = detail;
    this.title = title;
  }
}

async function parseErrorMessage(response: Response): Promise<ApiError> {
  const text = await response.text().catch(() => "");
  if (text) {
    try {
      const json = JSON.parse(text) as { detail?: string; title?: string; error?: string; message?: string };
      const detail = json.detail ?? json.error ?? json.message;
      const msg = detail ? `${detail} (${response.status})` : `${json.title ?? "Request failed"} (${response.status})`;
      return new ApiError(response.status, msg, detail, json.title);
    } catch {
      return new ApiError(response.status, `${text} (${response.status})`);
    }
  }
  return new ApiError(response.status, `Request failed (${response.status})`);
}

export async function apiRequest<T>(
  path: string,
  options?: RequestInit & { tenantId?: string | null },
): Promise<T> {
  const { tenantId, ...init } = options ?? {};
  const headers = new Headers(init.headers);
  if (tenantId) {
    headers.set("x-tenant-id", tenantId);
  }
  if (
    init.body !== undefined &&
    !(init.body instanceof FormData) &&
    !headers.has("content-type")
  ) {
    headers.set("content-type", "application/json");
  }
  const normalizedPath = path.startsWith("/") ? path.slice(1) : path;
  const response = await fetch(`/api/backend/${normalizedPath}`, {
    ...init,
    headers,
    cache: "no-store",
  });
  if (!response.ok) {
    throw await parseErrorMessage(response);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  const contentType = response.headers.get("content-type") ?? "";
  if (contentType.includes("application/json")) {
    return (await response.json()) as T;
  }
  return (await response.text()) as unknown as T;
}

export async function tenantRequest<T>(
  tenantId: string,
  path: string,
  options?: RequestInit,
): Promise<T> {
  return apiRequest<T>(path, { ...options, tenantId });
}
