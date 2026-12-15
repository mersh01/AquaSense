const STORAGE_KEY = "aquasense.devTenantId";

export function getDevTenantId(): string | null {
  if (typeof window === "undefined") {
    return null;
  }
  const value = window.sessionStorage.getItem(STORAGE_KEY);
  return value && value.length > 0 ? value : null;
}

export function setDevTenantId(tenantId: string): void {
  window.sessionStorage.setItem(STORAGE_KEY, tenantId.trim());
  window.dispatchEvent(new Event("aquasense-tenant-changed"));
}