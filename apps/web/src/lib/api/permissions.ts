import { apiRequest } from "@/lib/api/http";

export type CurrentUserPermissions = {
  tenantId: string;
  permissionCodes: string[];
};

export async function fetchCurrentUserPermissions(
  tenantId: string,
): Promise<CurrentUserPermissions> {
  return apiRequest<CurrentUserPermissions>("users/me/permissions", { tenantId });
}
