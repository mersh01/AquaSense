const API_BASE =
  process.env.AQUASENSE_BACKEND_URL ?? process.env.NEXT_PUBLIC_API_BASE_URL ?? "http://localhost:8080/api/v1";

export type PlatformInfo = {
  name: string;
  version: string;
  apiBasePath: string;
  tenantLifecycleRequiresApproval: boolean;
};

export async function fetchPlatformInfo(): Promise<PlatformInfo> {
  const response = await fetch(`${API_BASE}/platform/info`, {
    cache: "no-store",
    signal: AbortSignal.timeout(3500),
  });
  if (!response.ok) {
    throw new Error(`API error: ${response.status}`);
  }
  return response.json() as Promise<PlatformInfo>;
}