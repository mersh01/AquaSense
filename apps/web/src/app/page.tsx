import { AppShell } from "@/components/layout/app-shell";
import { HomeModuleLinks } from "@/components/layout/home-module-links";
import { fetchPlatformInfo } from "@/lib/api/client";

export default async function Home() {
  let platform: Awaited<ReturnType<typeof fetchPlatformInfo>> | null = null;
  let apiError: string | null = null;

  try {
    platform = await fetchPlatformInfo();
  } catch (error) {
    apiError =
      error instanceof Error ? error.message : "Unable to reach backend API";
  }

  return (
    <AppShell>
      <section className="space-y-4">
        <h1 className="text-2xl font-semibold text-slate-900">
          Smart Water Management Platform
        </h1>
        <p className="max-w-2xl text-sm leading-6 text-slate-600">
          Tenant operations console for the AquaSense ERP. Use the links below or the navigation bar
          after you choose a tenant.
        </p>

        <HomeModuleLinks />

        <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
          <h2 className="text-sm font-medium text-slate-800">Backend status</h2>
          {platform ? (
            <dl className="mt-3 grid gap-2 text-sm sm:grid-cols-3">
              <div>
                <dt className="text-slate-500">Product</dt>
                <dd className="font-medium">{platform.name}</dd>
              </div>
              <div>
                <dt className="text-slate-500">Version</dt>
                <dd className="font-medium">{platform.version}</dd>
              </div>
              <div>
                <dt className="text-slate-500">API base</dt>
                <dd className="font-medium">{platform.apiBasePath}</dd>
              </div>
            </dl>
          ) : (
            <p className="mt-2 text-sm text-amber-700">
              {apiError ?? "Backend unavailable"}. Start PostgreSQL and the
              Spring Boot application locally, or adjust{" "}
              <code className="rounded bg-slate-100 px-1">NEXT_PUBLIC_API_BASE_URL</code>.
            </p>
          )}
        </div>
      </section>
    </AppShell>
  );
}