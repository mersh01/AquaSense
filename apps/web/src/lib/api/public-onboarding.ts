import { ApiError } from "./http";

async function publicRequest<T>(path: string, options?: RequestInit): Promise<T> {
  const headers = new Headers(options?.headers);
  if (options?.body && !headers.has("content-type")) {
    headers.set("content-type", "application/json");
  }
  const response = await fetch(`/api/backend/public/onboarding/${path}`, {
    ...options,
    headers,
    cache: "no-store",
  });
  if (!response.ok) {
    const text = await response.text().catch(() => "");
    try {
      const json = JSON.parse(text) as { detail?: string; title?: string };
      throw new ApiError(response.status, json.detail ?? json.title ?? `Request failed (${response.status})`);
    } catch (cause) {
      if (cause instanceof ApiError) throw cause;
      throw new ApiError(response.status, text || `Request failed (${response.status})`);
    }
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

export type InvitePreview = { inviteeName: string; expiresAt: string };

export function previewStaffInvite(tenantId: string, token: string) {
  return publicRequest<InvitePreview>("staff-invite/preview", {
    method: "POST",
    body: JSON.stringify({ tenantId, token }),
  });
}

export function startStaffInvite(tenantId: string, token: string, phone: string) {
  return publicRequest<{ challengeId: string }>("staff-invite/start", {
    method: "POST",
    body: JSON.stringify({ tenantId, token, phone }),
  });
}

export function verifyStaffInvite(tenantId: string, challengeId: string, phone: string, code: string) {
  return publicRequest<{ continuation: string }>("staff-invite/verify-phone", {
    method: "POST",
    body: JSON.stringify({ tenantId, challengeId, phone, code }),
  });
}

export function completeStaffInvite(tenantId: string, continuation: string, password: string, email?: string) {
  return publicRequest<void>("staff-invite/complete", {
    method: "POST",
    body: JSON.stringify({ tenantId, continuation, password, email: email || undefined }),
  });
}
