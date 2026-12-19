import { AppShell } from "@/components/layout/app-shell";
import { HomeModuleLinks } from "@/components/layout/home-module-links";
import { fetchPlatformInfo } from "@/lib/api/client";

export default async function Home() {
  const platform = await fetchPlatformInfo().catch(() => null);
  return (
    <AppShell online={Boolean(platform)}>
      <HomeModuleLinks platform={platform} />
    </AppShell>
  );
}
