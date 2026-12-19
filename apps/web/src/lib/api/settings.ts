import { tenantRequest } from "@/lib/api/http";

export type TenantSettingsMap = Record<string, Record<string, unknown>>;

export type TenantSettingsResponse = {
  tenantId: string;
  settings: TenantSettingsMap;
  generalReadOnly?: boolean;
};

export async function getTenantSettings(
  tenantId: string,
): Promise<TenantSettingsResponse> {
  return checkScope(tenantId, await tenantRequest<TenantSettingsResponse>(tenantId, "tenant/settings"));
}

export async function patchTenantSettings(
  tenantId: string,
  settings: TenantSettingsMap,
): Promise<TenantSettingsResponse> {
  const updated = await tenantRequest<TenantSettingsResponse>(tenantId, "tenant/settings", {
    method: "PATCH",
    body: JSON.stringify({ settings }),
  });
  return checkScope(tenantId, updated);
}

function checkScope(tenantId: string, response: TenantSettingsResponse) {
  if (response.tenantId !== tenantId) throw new Error("Settings do not match the selected utility.");
  // Older servers returned callback credentials and replaced entire sections.
  // Don't cache those credentials or let a partial edit clear them.
  const { paymentSandboxCallbackSecret, ...general } = response.settings.general ?? {};
  return {
    tenantId,
    settings: { ...response.settings, general },
    generalReadOnly: Boolean(paymentSandboxCallbackSecret),
  };
}
