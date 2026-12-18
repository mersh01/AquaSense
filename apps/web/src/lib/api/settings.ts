import { tenantRequest } from "@/lib/api/http";

export type TenantSettingsMap = Record<string, Record<string, unknown>>;

export type TenantSettingsResponse = {
  tenantId: string;
  settings: TenantSettingsMap;
};

export async function getTenantSettings(
  tenantId: string,
): Promise<TenantSettingsResponse> {
  return tenantRequest<TenantSettingsResponse>(tenantId, "tenant/settings");
}

export async function patchTenantSettings(
  tenantId: string,
  settings: TenantSettingsMap,
): Promise<TenantSettingsResponse> {
  return tenantRequest<TenantSettingsResponse>(tenantId, "tenant/settings", {
    method: "PATCH",
    body: JSON.stringify({ settings }),
  });
}
