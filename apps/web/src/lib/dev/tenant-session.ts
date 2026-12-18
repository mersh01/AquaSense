const STORAGE_KEY = "aquasense.devTenantId";
export const TENANT_CHANGED_EVENT = "aquasense-tenant-changed";

export function getDevTenantId(): string | null {
  if (typeof window === "undefined") {
    return null;
  }
  const value = window.sessionStorage.getItem(STORAGE_KEY);
  return value && value.length > 0 ? value : null;
}

export function setDevTenantId(tenantId: string): void {
  if (typeof window === "undefined") {
    return;
  }
  const trimmed = tenantId.trim();
  if (!trimmed) {
    window.sessionStorage.removeItem(STORAGE_KEY);
  } else {
    window.sessionStorage.setItem(STORAGE_KEY, trimmed);
  }
  window.dispatchEvent(new Event(TENANT_CHANGED_EVENT));
}

export function clearDevTenantId(): void {
  if (typeof window === "undefined") {
    return;
  }
  window.sessionStorage.removeItem(STORAGE_KEY);
  window.dispatchEvent(new Event(TENANT_CHANGED_EVENT));
}
