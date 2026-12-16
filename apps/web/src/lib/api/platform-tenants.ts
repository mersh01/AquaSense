/** Platform-operator APIs (no tenant header). */

export type PlatformTenant = {
  id: string;
  name: string;
  code: string;
  status: string;
  timezone: string;
  currencyCode: string;
  contactEmail: string | null;
  contactPhone: string | null;
  nationalReportingParticipant: boolean;
};

async function platformFetch(path: string, init?: RequestInit): Promise<Response> {
  return fetch(`/api/backend/platform/tenants${path}`, {
    ...init,
    cache: "no-store",
    headers: {
      "Content-Type": "application/json",
      ...(init?.headers ?? {}),
    },
  });
}

export async function listPlatformTenants(): Promise<PlatformTenant[]> {
  const res = await platformFetch("");
  if (!res.ok) {
    throw new Error(`Failed to load tenants (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant[]>;
}

export async function suspendPlatformTenant(id: string): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/suspend`, { method: "POST" });
  if (!res.ok) {
    throw new Error(`Failed to suspend tenant (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

export async function activatePlatformTenant(id: string): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/activate`, { method: "POST" });
  if (!res.ok) {
    throw new Error(`Failed to activate tenant (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}

export async function setNationalReportingParticipant(
  id: string,
  participant: boolean,
): Promise<PlatformTenant> {
  const res = await platformFetch(`/${id}/national-reporting`, {
    method: "PATCH",
    body: JSON.stringify({ participant }),
  });
  if (!res.ok) {
    throw new Error(`Failed to update national reporting (${res.status})`);
  }
  return res.json() as Promise<PlatformTenant>;
}